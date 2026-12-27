package dev.aquilacms.page.block;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.pageapp.blocks.BlocksApp;
import com.example.pageapp.blocks.HeroBlock;
import com.example.pageapp.blocks.ImageGalleryBlock;
import com.example.pageapp.blocks.LatestBlock;
import com.example.pageapp.broken.noview.NoViewApp;
import com.example.pageapp.broken.sameblock.SameBlockApp;
import dev.aquilacms.cms.content.CmsRecordClasses;
import dev.aquilacms.cms.records.CmsRecordRegistry;
import dev.aquilacms.cms.types.CmsFieldDescriptor;
import dev.aquilacms.core.AquilaStartupException;
import dev.aquilacms.page.PageApps;
import org.junit.jupiter.api.Test;

/** Which blocks a running site has, and what stops a start. */
class BlocksIT {

    @Test
    void siteAndModuleBlocksAreFound() {
        try (var app = PageApps.start(BlocksApp.class)) {
            CmsRecordRegistry records = app.getBean(CmsRecordRegistry.class);

            assertThat(records.namesFor("test", AquilaPageBlock.class))
                    .containsExactly("button", "hero", "image-gallery", "latest", "rich-text");
            assertThat(records.get("hero").recordClass()).isEqualTo(HeroBlock.class);
            assertThat(records.get("image-gallery").recordClass()).isEqualTo(ImageGalleryBlock.class);
            assertThat(records.get("latest").recordClass()).isEqualTo(LatestBlock.class);
            assertThat(records.get("rich-text").recordClass()).isEqualTo(RichTextBlock.class);
            assertThat(records.get("hero").fields()).extracting(CmsFieldDescriptor::name)
                    .containsExactlyInAnyOrder("slot", "source", "heading", "image");
            assertThat(app.getBean("aquilaPageBlockClasses", CmsRecordClasses.class).classes())
                    .containsExactly(RichTextBlock.class);
        }
    }

    @Test
    void blockWithoutAViewStopsStartup() {
        assertThatThrownBy(() -> PageApps.start(NoViewApp.class))
                .isInstanceOf(AquilaStartupException.class)
                .hasMessage("Page block com.example.pageapp.broken.noview.PullQuoteBlock has no view file; create "
                        + "classpath:/templates/blocks/pull-quote.html");
    }

    @Test
    void viewCheckFollowsTheThymeleafPrefixAndSuffix() {
        assertThatThrownBy(() -> PageApps.start(NoViewApp.class,
                "spring.thymeleaf.prefix=classpath:/elsewhere/", "spring.thymeleaf.suffix=.htm"))
                .isInstanceOf(AquilaStartupException.class)
                .hasMessageEndingWith("create classpath:/elsewhere/blocks/pull-quote.htm");
    }

    @Test
    void twoBlocksWithTheSameNameStopStartup() {
        // The CMS's own check.
        assertThatThrownBy(() -> PageApps.start(SameBlockApp.class))
                .rootCause()
                .isInstanceOf(AquilaStartupException.class)
                .hasMessageContaining("Two record classes have the name 'rich-text'")
                .hasMessageContaining("dev.aquilacms.page.block.RichTextBlock")
                .hasMessageContaining("com.example.pageapp.broken.sameblock.RichTextBlock");
    }
}
