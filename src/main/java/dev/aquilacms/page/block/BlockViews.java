package dev.aquilacms.page.block;

import dev.aquilacms.cms.records.CmsRecordRegistry;
import dev.aquilacms.cms.records.RecordDescriptor;
import dev.aquilacms.cms.types.CmsTypeDescriptor;
import dev.aquilacms.cms.types.CmsTypeRegistry;
import dev.aquilacms.core.AquilaStartupException;
import dev.aquilacms.page.ClassNames;
import dev.aquilacms.page.ViewFiles;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;

/**
 * Finds a block's view file: by the name of its class, so {@code HeroBlock} is drawn by {@code blocks/hero.html}, or
 * by the name the block gives in {@link AquilaPageBlock#viewName}.
 *
 * <p>It also stops the start if a block has no view file, instead of failing when the first visitor asks for a page
 * with such a block. A {@link SmartInitializingSingleton} is called once every bean has been created, so the check
 * runs while the site starts.
 */
public class BlockViews implements SmartInitializingSingleton {

    static final String FOLDER = "blocks/";
    private static final String SUFFIX = "Block";

    // Parts of letters, digits, - and _ with single slashes between them. So a name can't climb out of the views folder
    // ("..") and can't be read by Thymeleaf as anything but a file's name, such as a fragment or an expression.
    // The doubled + never goes back to try another way of matching. Without it Java keeps a place to go back to for
    // every slash, and a long name runs out of stack.
    private static final Pattern VIEW_NAME = Pattern.compile("[A-Za-z0-9_-]++(?:/[A-Za-z0-9_-]++)*+");

    // Far more than a file's name needs. A stored text can be of any length, so it is measured before it is matched.
    private static final int MAX_NAME_LENGTH = 200;

    private static final Logger log = LoggerFactory.getLogger(BlockViews.class);

    private final CmsTypeRegistry types;
    private final CmsRecordRegistry records;
    private final ViewFiles files;
    private final ResourceLoader resources;

    /** What has been warned of, so that a page with many visitors says it only once. */
    private final Set<Refusal> warned = ConcurrentHashMap.newKeySet();

    private record Refusal(Class<?> block, String view) {}

    public BlockViews(CmsTypeRegistry types, CmsRecordRegistry records, Environment environment,
            ResourceLoader resources) {
        this.types = types;
        this.records = records;
        this.files = new ViewFiles(environment, resources);
        this.resources = resources;
    }

    /**
     * The Thymeleaf view name: {@code blocks/image-gallery} for {@code ImageGalleryBlock}. A name pinned with
     * {@code @CmsRecord} is only what pages store, so it doesn't count here: the file is always named after the class.
     */
    public static String viewOf(Class<? extends AquilaPageBlock> blockClass) {
        String name = blockClass.getSimpleName();
        // A class called just "Block" keeps its name, because nothing would be left of it.
        if (name.endsWith(SUFFIX) && name.length() > SUFFIX.length()) {
            name = name.substring(0, name.length() - SUFFIX.length());
        }
        // Words with hyphens between them, as the CMS does for the stored name.
        return FOLDER + ClassNames.splitWords(name, "-").toLowerCase(Locale.ROOT);
    }

    /**
     * The view that draws this block: the one its {@link AquilaPageBlock#viewName} names, if that is a view name and
     * the view exists, and otherwise the one named after its class.
     */
    public String viewFor(AquilaPageBlock block) {
        String named = block.viewName();
        String ofClass = viewOf(block.getClass());
        if (named == null) {
            return ofClass;
        }
        // The shape is checked first: a name that fails it must reach neither the disk nor Thymeleaf. Whether the view
        // exists is asked every time, so that a file added while the site runs is found.
        boolean valid = isViewName(named);
        if (valid && exists(named)) {
            return named;
        }
        // Cut short, so that neither the log nor the memory of what was warned of can be filled by one name.
        String shown = named.length() <= MAX_NAME_LENGTH ? named : named.substring(0, MAX_NAME_LENGTH) + "...";
        if (warned.add(new Refusal(block.getClass(), shown))) {
            String why = valid ? "does not exist; create " + fileOf(named)
                    : "is not a view name: only letters, digits, - and _ between single slashes";
            // A refused name can hold anything, and a line break in it would look like another line of the log.
            log.warn("Page block {} asked for the view \"{}\", which {}. It was drawn with {}.",
                    block.getClass().getName(), shown.replaceAll("\\p{Cntrl}", "?"), why, ofClass);
        }
        return ofClass;
    }

    /**
     * Whether a name has the shape of a view name, whether or not there is such a view: at most 200 characters, of
     * letters, digits, {@code -} and {@code _}, with single slashes between the parts.
     */
    public static boolean isViewName(String name) {
        return name.length() <= MAX_NAME_LENGTH && VIEW_NAME.matcher(name).matches();
    }

    /** The path of the file to create for a view: {@code classpath:/templates/blocks/hero.html}. */
    public String fileOf(String view) {
        return files.locationOf(view);
    }

    @Override
    public void afterSingletonsInstantiated() {
        // Every block that some item, such as a page, can hold.
        for (CmsTypeDescriptor type : types.all()) {
            for (RecordDescriptor record : records.reachableFrom(type)) {
                if (AquilaPageBlock.class.isAssignableFrom(record.recordClass())) {
                    Class<? extends AquilaPageBlock> block = record.recordClass().asSubclass(AquilaPageBlock.class);
                    if (!exists(viewOf(block))) {
                        throw new AquilaStartupException("Page block " + block.getName() + " has no view file; create "
                                + fileOf(viewOf(block)));
                    }
                }
            }
        }
    }

    /**
     * Whether Thymeleaf will find the view. It looks where Thymeleaf will: where the site's settings say, and for a
     * view under {@code blocks/} also where {@link BlockViewResolver} does, which looks for no others.
     */
    public boolean exists(String view) {
        return files.exists(view) || view.startsWith(FOLDER)
                && resources.getResource(BlockViewResolver.PREFIX + view + BlockViewResolver.SUFFIX).exists();
    }
}
