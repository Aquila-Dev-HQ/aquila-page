package dev.aquilacms.page.block;

import dev.aquilacms.cms.records.CmsRecordRegistry;
import dev.aquilacms.cms.records.RecordDescriptor;
import dev.aquilacms.cms.types.CmsTypeDescriptor;
import dev.aquilacms.cms.types.CmsTypeRegistry;
import dev.aquilacms.core.AquilaStartupException;
import dev.aquilacms.page.ClassNames;
import dev.aquilacms.page.ViewFiles;
import java.util.Locale;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;

/**
 * Finds a block's view file by the name of its class: {@code HeroBlock} is drawn by {@code blocks/hero.html}.
 *
 * <p>It also stops the start if a block has no view file, instead of failing when the first visitor asks for a page
 * with such a block. A {@link SmartInitializingSingleton} is called once every bean has been created, so the check
 * runs while the site starts.
 */
public class BlockViews implements SmartInitializingSingleton {

    static final String FOLDER = "blocks/";
    private static final String SUFFIX = "Block";

    private final CmsTypeRegistry types;
    private final CmsRecordRegistry records;
    private final ViewFiles files;
    private final ResourceLoader resources;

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

    @Override
    public void afterSingletonsInstantiated() {
        // Every block that some item, such as a page, can hold.
        for (CmsTypeDescriptor type : types.all()) {
            for (RecordDescriptor record : records.reachableFrom(type)) {
                if (AquilaPageBlock.class.isAssignableFrom(record.recordClass())) {
                    Class<? extends AquilaPageBlock> block = record.recordClass().asSubclass(AquilaPageBlock.class);
                    if (!exists(viewOf(block))) {
                        throw new AquilaStartupException("Page block " + block.getName() + " has no view file; create "
                                + files.locationOf(viewOf(block)));
                    }
                }
            }
        }
    }

    /** Looks where Thymeleaf will: where the site's settings say, then where {@link BlockViewResolver} does. */
    private boolean exists(String view) {
        return files.exists(view)
                || resources.getResource(BlockViewResolver.PREFIX + view + BlockViewResolver.SUFFIX).exists();
    }
}
