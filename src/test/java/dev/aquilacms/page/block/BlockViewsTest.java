package dev.aquilacms.page.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.blocks.HeroBlock;
import com.example.pageapp.blocks.ImageGalleryBlock;
import dev.aquilacms.cms.content.CmsRecord;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.mock.env.MockEnvironment;

@ExtendWith(OutputCaptureExtension.class)
class BlockViewsTest {

    // The names the views were looked up for, as addresses.
    private final List<String> lookedUp = new ArrayList<>();

    // The registries are only asked while a site starts.
    private final BlockViews views = new BlockViews(null, null, new MockEnvironment(), new DefaultResourceLoader() {
        @Override
        public Resource getResource(String location) {
            lookedUp.add(location);
            return super.getResource(location);
        }
    });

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

    @Test
    void refusesNamesOutsideTheShape() {
        for (String name : new String[] {"", "/blocks/x", "blocks/x/", "blocks//x", "../x", "blocks/../x",
                "blocks/x.html", "blocks/x y", "blocks/x::y", "~{x}", "${7*7}", "blocks/é"}) {
            assertThat(BlockViews.isViewName(name)).as(name).isFalse();
        }
        assertThat(BlockViews.isViewName(null)).isFalse();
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

    @Test
    void existsLooksUpOnlyViewNames() {
        for (String name : new String[] {null, "", "../templates/blocks/hero", "blocks//hero", "blocks/price$table",
                "a".repeat(201)}) {
            assertThat(views.exists(name)).as(name).isFalse();
        }
        assertThat(lookedUp).isEmpty();

        assertThat(views.exists("blocks/hero")).isTrue();
        assertThat(views.exists("blocks/nope")).isFalse();
    }

    @Test
    void fileOfAnswersForAnyText() {
        assertThat(views.fileOf("blocks/price$table")).isEqualTo("classpath:/templates/blocks/price$table.html");
    }

    @Test
    void saysWhatAViewNameIsForANameOfTheRightLettersThatIsTooLong(CapturedOutput output) {
        views.viewFor(naming("a".repeat(201)));

        assertThat(output.getAll()).contains("a...\", which is not a view name: at most 200 of the characters a-z, "
                + "A-Z, 0-9, - and _, with single slashes between the parts. It was drawn with blocks/naming.");
    }

    @Test
    void aNameCannotStartANewLineInTheLog(CapturedOutput output) {
        views.viewFor(naming("a\nb\rc\u0085d\u2028e\u2029f"));

        assertThat(output.getAll()).contains("asked for the view \"a?b?c?d?e?f\"");
    }

    @Test
    void stopsWarningAfterManyNames(CapturedOutput output) {
        for (int i = 0; i < BlockViews.MAX_WARNINGS + 50; i++) {
            assertThat(views.viewFor(naming("blocks/nope-" + i))).isEqualTo("blocks/naming");
        }

        List<String> logged = output.getAll().lines().filter(line -> line.contains("WARN")).toList();
        assertThat(logged).hasSize(BlockViews.MAX_WARNINGS + 1);
        assertThat(logged.get(BlockViews.MAX_WARNINGS - 1)).contains("nope-" + (BlockViews.MAX_WARNINGS - 1) + "\"");
        assertThat(logged.getLast()).contains("not logged until the site restarts");
    }

    /** A block that asks for this view. */
    private static AquilaPageBlock naming(String view) {
        // Declared here for the same reason as above.
        class NamingBlock extends AquilaPageBlock {
            @Override
            protected String viewName() {
                return view;
            }
        }
        return new NamingBlock();
    }
}
