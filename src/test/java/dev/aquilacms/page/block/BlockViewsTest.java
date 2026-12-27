package dev.aquilacms.page.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.blocks.HeroBlock;
import com.example.pageapp.blocks.ImageGalleryBlock;
import dev.aquilacms.cms.content.CmsRecord;
import org.junit.jupiter.api.Test;

class BlockViewsTest {

    @Test
    void viewIsNamedAfterTheClass() {
        assertThat(BlockViews.viewOf(HeroBlock.class)).isEqualTo("blocks/hero");
        assertThat(BlockViews.viewOf(ImageGalleryBlock.class)).isEqualTo("blocks/image-gallery");
        assertThat(BlockViews.viewOf(RichTextBlock.class)).isEqualTo("blocks/rich-text");
    }

    @Test
    void pinnedNameDoesNotChangeTheView() {
        // Declared inside the method on purpose: the test sites scan this package for blocks too, and would find a
        // nested class and miss its view.
        @CmsRecord(name = "old")
        class PriceTableBlock extends AquilaPageBlock {}

        assertThat(BlockViews.viewOf(PriceTableBlock.class)).isEqualTo("blocks/price-table");
    }
}
