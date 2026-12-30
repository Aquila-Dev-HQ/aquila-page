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

    @Test
    void acceptsNamesInTheShape() {
        for (String name : new String[] {"blocks/hero", "blocks/hero--dark", "a/b_c/d-1"}) {
            assertThat(BlockViews.isViewName(name)).as(name).isTrue();
        }
    }

    // Null is not asked: it means the view named after the class.
    @Test
    void refusesNamesOutsideTheShape() {
        for (String name : new String[] {"", "/blocks/x", "blocks/x/", "blocks//x", "../x", "blocks/../x",
                "blocks/x.html", "blocks/x y", "blocks/x::y", "~{x}", "${7*7}", "blocks/é"}) {
            assertThat(BlockViews.isViewName(name)).as(name).isFalse();
        }
    }

    @Test
    void refusesANameThatIsTooLong() {
        assertThat(BlockViews.isViewName("a".repeat(200))).isTrue();
        assertThat(BlockViews.isViewName("a".repeat(201))).isFalse();
    }

    // A pattern tried on a name like this can run out of stack, so the length has to be looked at first.
    @Test
    void aVeryLongNameWithManySlashesIsRefusedWithoutAnError() {
        assertThat(BlockViews.isViewName("a/".repeat(50_000) + "a")).isFalse();
    }
}
