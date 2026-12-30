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

    // Parts of ASCII letters, digits, - and _ with single slashes between them. So a name can't climb out of the views
    // folder ("..") and can't be read by Thymeleaf as anything but a file's name, such as a fragment or an expression.
    // The doubled + never goes back to try another way of matching. Without it Java keeps a place to go back to for
    // every slash, and a long name runs out of stack.
    private static final Pattern VIEW_NAME = Pattern.compile("[A-Za-z0-9_-]++(?:/[A-Za-z0-9_-]++)*+");

    // Far more than a file's name needs. A stored text can be of any length, so it is measured before it is matched.
    private static final int MAX_NAME_LENGTH = 200;

    // What could look like the start of another line of the log: the control characters, and the two line breaks that
    // Unicode counts apart from them.
    private static final Pattern LINE_BREAKING = Pattern.compile("[\\p{Cc}\\u2028\\u2029]");

    // How many different refusals are remembered and logged. A block may build a name from something a visitor sends,
    // and then every request could bring a new one.
    static final int MAX_WARNINGS = 1_000;

    private static final Logger log = LoggerFactory.getLogger(BlockViews.class);

    private final CmsTypeRegistry types;
    private final CmsRecordRegistry records;
    private final ViewFiles files;
    private final ResourceLoader resources;

    /** What has been warned of, at most MAX_WARNINGS entries, so that a page with many visitors says it only once. */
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
        if (valid && hasFile(named)) {
            return named;
        }
        warn(block.getClass(), named, valid, ofClass);
        return ofClass;
    }

    private void warn(Class<?> block, String named, boolean valid, String ofClass) {
        // Cut short, so that neither the log nor the memory of what was warned of can be filled by one name.
        String shown = named.length() <= MAX_NAME_LENGTH ? named : named.substring(0, MAX_NAME_LENGTH) + "...";
        Refusal refusal = new Refusal(block, shown);
        // Asked before the lock is taken, because every later visitor of the page ends here.
        if (warned.size() >= MAX_WARNINGS || warned.contains(refusal)) {
            return;
        }
        // One at a time, so that two requests cannot both add the last one.
        synchronized (warned) {
            if (warned.size() >= MAX_WARNINGS || !warned.add(refusal)) {
                return;
            }
            String why = valid ? "does not exist; create " + fileOf(named)
                    : "is not a view name: at most " + MAX_NAME_LENGTH + " of the characters a-z, A-Z, 0-9, - and _, "
                            + "with single slashes between the parts";
            log.warn("Page block {} asked for the view \"{}\", which {}. It was drawn with {}.",
                    block.getName(), LINE_BREAKING.matcher(shown).replaceAll("?"), why, ofClass);
            if (warned.size() == MAX_WARNINGS) {
                log.warn("Page blocks have asked for {} views that could not be used. Further such warnings are not "
                        + "logged until the site restarts.", MAX_WARNINGS);
            }
        }
    }

    /**
     * Whether a name has the shape of a view name, whether or not there is such a view: at most 200 of the characters
     * {@code a-z}, {@code A-Z}, {@code 0-9}, {@code -} and {@code _}, with single slashes between the parts, which
     * count too. False for null. A name that a block gives in {@link AquilaPageBlock#viewName} is only used if it has
     * this shape.
     */
    public static boolean isViewName(String name) {
        return name != null && name.length() <= MAX_NAME_LENGTH && VIEW_NAME.matcher(name).matches();
    }

    /**
     * The path of the file to create for a view: {@code classpath:/templates/blocks/hero.html}. It answers for any
     * text, without checking that it {@linkplain #isViewName is a view name} or that the file exists. So the answer is
     * for showing to a person; don't open a file by it unless the name has been checked.
     */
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
                    // Not exists: a class may have a letter in its name that no view name may have, such as ü.
                    if (!hasFile(viewOf(block))) {
                        throw new AquilaStartupException("Page block " + block.getName() + " has no view file; create "
                                + fileOf(viewOf(block)));
                    }
                }
            }
        }
    }

    /**
     * Whether a block that gives this name in {@link AquilaPageBlock#viewName} is drawn with it: it
     * {@linkplain #isViewName is a view name}, and Thymeleaf will find the view. False for null and for any other text,
     * for which nothing is looked up, so any stored text can be asked about. True does not mean that the view is one
     * the block offers: it can be any view of the site.
     *
     * <p>So it is also false for the view of a class with another letter in its name, such as {@code ü}, although that
     * class is drawn with it.
     */
    public boolean exists(String view) {
        return isViewName(view) && hasFile(view);
    }

    // Looks where Thymeleaf will: where the site's settings say, and for a view under blocks/ also where
    // BlockViewResolver does, which looks for no others. It takes any text, so a name that a block gives has to be
    // checked before.
    private boolean hasFile(String view) {
        return files.exists(view) || view.startsWith(FOLDER)
                && resources.getResource(BlockViewResolver.PREFIX + view + BlockViewResolver.SUFFIX).exists();
    }
}
