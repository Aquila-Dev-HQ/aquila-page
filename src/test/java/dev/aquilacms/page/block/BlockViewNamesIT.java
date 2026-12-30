package dev.aquilacms.page.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.dollar.DollarApp;
import com.example.pageapp.dollar.Price$TableBlock;
import com.example.pageapp.views.ChoosingBlock;
import com.example.pageapp.views.ViewsApp;
import dev.aquilacms.cms.records.CmsRecordRegistry;
import dev.aquilacms.page.PageApps;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Which view draws a block that names one, as a visitor sees it. Tests share one site, where each page holds one block
 * and has the block's {@code look} in its slug.
 */
@ExtendWith(OutputCaptureExtension.class)
class BlockViewNamesIT {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private static ConfigurableApplicationContext app;
    private static long template;

    @BeforeAll
    static void start() {
        app = PageApps.start(ViewsApp.class);
        template = template(app, "pages/two-slots");
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @Test
    void nullMeansTheViewNamedAfterTheClass() throws Exception {
        assertThat(drawnWith("unset", null)).contains("<p class=\"standard\">Hello</p>");
    }

    @Test
    void aNamedViewDrawsTheBlock() throws Exception {
        // The name is built from what prepare set aside, and the view still gets the page.
        assertThat(drawnWith("dark", "dark")).contains("<p class=\"dark\">Hello</p>", "<span>dark</span>")
                .doesNotContain("class=\"standard\"");
    }

    @Test
    void theWrapperIsStillTheClasss() throws Exception {
        assertThat(drawnWith("wrapped", "dark"))
                .containsPattern("<div class=\"block block-choosing\">\\s*<p class=\"dark\">");
    }

    @Test
    void aNamedViewOutsideBlocksIsFoundInTheSite() throws Exception {
        assertThat(drawnWith("part", "raw:parts/choosing-part")).contains("<p class=\"part\">Hello</p>");
    }

    @Test
    void aMissingViewIsDrawnWithTheClassView() throws Exception {
        assertThat(drawnWith("missing", "missing")).contains("<p class=\"standard\">Hello</p>");
    }

    @Test
    void aRefusedNameIsDrawnWithTheClassView(CapturedOutput output) throws Exception {
        assertThat(drawnWith("fragment", "raw:blocks/x::y")).contains("<p class=\"standard\">Hello</p>");
        assertThat(drawnWith("climbing", "raw:../x")).contains("<p class=\"standard\">Hello</p>");

        String refused = "\", which is not a view name: at most 200 of the characters a-z, A-Z, 0-9, - and _, "
                + "with single slashes between the parts. It was drawn with blocks/choosing.";
        assertThat(output.getAll()).contains("asked for the view \"blocks/x::y" + refused,
                "asked for the view \"../x" + refused);
    }

    @Test
    void aVeryLongStoredNameIsDrawnWithTheClassView(CapturedOutput output) throws Exception {
        assertThat(drawnWith("endless", "raw:" + "a/".repeat(5_000) + "a"))
                .contains("<p class=\"standard\">Hello</p>");

        // Only the start of the name is logged.
        assertThat(warnings(output, "a/a/a/")).singleElement().asString()
                .contains("a/a/...\", which is not a view name")
                .hasSizeLessThan(600);
    }

    @Test
    void warnsOncePerBlockClassAndView(CapturedOutput output) throws Exception {
        // A site of its own, which has warned of nothing yet, whichever test ran first.
        try (var site = PageApps.start(ViewsApp.class)) {
            long pages = template(site, "pages/two-slots");
            page(site, pages, "missing", "missing");
            page(site, pages, "other", "other");
            long before = warnings(output, "blocks/choosing--missing").size();

            drawn(site, "/missing");
            drawn(site, "/missing");
            drawn(site, "/other");

            List<String> missing = warnings(output, "blocks/choosing--missing");
            assertThat(missing).hasSize((int) before + 1);
            assertThat(missing.getLast()).endsWith("Page block " + ChoosingBlock.class.getName()
                    + " asked for the view \"blocks/choosing--missing\", which does not exist; create "
                    + site.getBean(BlockViews.class).fileOf("blocks/choosing--missing")
                    + ". It was drawn with blocks/choosing.");
            assertThat(warnings(output, "blocks/choosing--other")).hasSize(1);
        }
    }

    @Test
    void aViewAddedLaterIsUsedWithoutARestart(@TempDir Path views) throws Exception {
        Files.createDirectories(views.resolve("blocks"));
        Files.createDirectories(views.resolve("pages"));
        Files.writeString(views.resolve("blocks/choosing.html"), "<p class=\"early\">early</p>");
        Files.writeString(views.resolve("pages/one-slot.html"), "<body><aquila:slot name=\"content\"/></body>");
        try (var site = PageApps.start(ViewsApp.class, "spring.thymeleaf.cache=false",
                "spring.thymeleaf.prefix=" + views.toUri())) {
            page(site, template(site, "pages/one-slot"), "late", "late");
            assertThat(drawn(site, "/late")).contains("<p class=\"early\">early</p>");

            Files.writeString(views.resolve("blocks/choosing--late.html"), "<p class=\"late\">late</p>");

            assertThat(drawn(site, "/late")).contains("<p class=\"late\">late</p>").doesNotContain("early");
        }
    }

    @Test
    void aModulesNamedViewIsFoundByASiteWithItsOwnPrefix() throws Exception {
        try (var site = PageApps.start(ViewsApp.class, "spring.thymeleaf.prefix=classpath:/elsewhere/",
                "spring.thymeleaf.suffix=.htm")) {
            long pages = template(site, "pages/one-slot");
            page(site, pages, "dark", "dark");
            page(site, pages, "part", "raw:parts/choosing-part");

            assertThat(drawn(site, "/dark")).contains("<p class=\"dark\">Hello</p>");
            // Only views under blocks/ are looked for beside the site's own folder, so this one is out of reach.
            assertThat(drawn(site, "/part")).contains("<p class=\"elsewhere\">Hello</p>");
        }
    }

    @Test
    void aBlockClassWithACharacterThatNoViewNameMayHaveIsDrawn() throws Exception {
        try (var site = PageApps.start(DollarApp.class)) {
            String type = site.getBean(CmsRecordRegistry.class).forClass(Price$TableBlock.class).name();
            PageApps.publish(site, PageApps.createPage(site, "prices",
                    Map.of("title", "Prices", "template", template(site, "pages/two-slots"),
                            "blocks", List.of(Map.of("_type", type, "slot", "content", "heading", "Hello")))));

            assertThat(drawn(site, "/prices")).contains("<p class=\"price-table\">Hello</p>");
            // Other code may only ask for names that a block could give.
            assertThat(site.getBean(BlockViews.class).exists("blocks/price$table")).isFalse();
        }
    }

    @Test
    void existsAndFileOfAnswerForAModule() {
        BlockViews views = app.getBean(BlockViews.class);

        assertThat(views.exists("blocks/choosing--dark")).isTrue();
        assertThat(views.exists("blocks/nope")).isFalse();
        assertThat(views.fileOf("blocks/nope")).endsWith("templates/blocks/nope.html");
    }

    /** Publishes a page with one choosing block, and gets it. */
    private static String drawnWith(String slug, String look) throws IOException, InterruptedException {
        page(app, template, slug, look);
        return drawn(app, "/" + slug);
    }

    private static long template(ApplicationContext site, String file) {
        return PageApps.createTemplate(site, Map.of("name", "Choosing", "file", file,
                "slots", List.of(Map.of("key", "content", "blocks", List.of()))));
    }

    private static void page(ApplicationContext site, long template, String slug, String look) {
        Map<String, Object> block = look == null
                ? Map.of("_type", "choosing", "slot", "content", "heading", "Hello")
                : Map.of("_type", "choosing", "slot", "content", "heading", "Hello", "look", look);
        PageApps.publish(site, PageApps.createPage(site, slug,
                Map.of("title", slug, "template", template, "blocks", List.of(block))));
    }

    private static String drawn(ApplicationContext site, String path) throws IOException, InterruptedException {
        HttpResponse<String> response = CLIENT.send(
                HttpRequest.newBuilder(URI.create(PageApps.baseUrl(site) + path)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response.body();
    }

    private static List<String> warnings(CapturedOutput output, String view) {
        return output.getAll().lines().filter(line -> line.contains("WARN") && line.contains(view)).toList();
    }
}
