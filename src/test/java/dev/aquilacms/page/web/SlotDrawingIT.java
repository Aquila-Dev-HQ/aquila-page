package dev.aquilacms.page.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.blocks.BlocksApp;
import com.example.pageapp.failing.FailingBlocksApp;
import com.example.pageapp.kept.KeptPagesApp;
import com.example.pageapp.override.OverrideApp;
import dev.aquilacms.cms.service.MediaService;
import dev.aquilacms.page.PageApps;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

/**
 * A page's blocks as a visitor gets them, over real HTTP. Tests share one site; each makes its own template and its own
 * page, whose slug is the template's name.
 */
@ExtendWith(OutputCaptureExtension.class)
class SlotDrawingIT {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final String TWO_SLOTS = "pages/two-slots";

    private static ConfigurableApplicationContext app;

    @BeforeAll
    static void start() {
        app = PageApps.start(BlocksApp.class);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @Test
    void blocksAreDrawnInOrderInTheirSlotsAndWrappers() throws Exception {
        long template = template(app, "ordered", TWO_SLOTS,
                slot("content", row("large", "hero", "banner-lg wide"), row("text", "rich-text", null)),
                slot("sidebar", row("side", "hero", "")));
        page(app, "ordered", template,
                hero("content", "large", "First"),
                hero("sidebar", "side", "Beside"),
                text("content", "text", "<p>Second</p>"),
                hero("content", "large", "Third"));

        String body = drawn("/ordered");

        assertThat(between(body, "<main>", "</main>")).isEqualToIgnoringWhitespace("""
                <div class="block block-hero banner-lg wide"><h2>First</h2></div>
                <div class="block block-rich-text"><p>Second</p></div>
                <div class="block block-hero banner-lg wide"><h2>Third</h2></div>""");
        assertThat(between(body, "<aside>", "</aside>")).isEqualToIgnoringWhitespace("""
                <div class="block block-hero"><h2>Beside</h2></div>""");
        assertThat(body).doesNotContain("aquila:slot");
    }

    @Test
    void rowEditedChangesThePage() throws Exception {
        long template = template(app, "row-edited", TWO_SLOTS, slot("content", row("r", "hero", "old-class")));
        page(app, "row-edited", template, hero("content", "r", "Hello"));
        assertThat(drawn("/row-edited")).contains("<div class=\"block block-hero old-class\">");

        updateTemplate(template, "row-edited", TWO_SLOTS, slot("content", row("r", "hero", "new-class")));

        assertThat(drawn("/row-edited")).contains("<div class=\"block block-hero new-class\">")
                .doesNotContain("old-class");
    }

    @Test
    void rowRemovedKeepsTheBlockWithoutItsClass() throws Exception {
        long template = template(app, "row-removed", TWO_SLOTS,
                slot("content", row("gone", "hero", "old-class"), row("stays", "hero", "other-class")));
        page(app, "row-removed", template, hero("content", "gone", "Hello"));
        assertThat(drawn("/row-removed")).contains("<div class=\"block block-hero old-class\">");

        updateTemplate(template, "row-removed", TWO_SLOTS, slot("content", row("stays", "hero", "other-class")));

        assertThat(between(drawn("/row-removed"), "<main>", "</main>"))
                .contains("<div class=\"block block-hero\">", "<h2>Hello</h2>");
    }

    @Test
    void templateSwitchKeepsBlocks() throws Exception {
        long both = template(app, "both-slots", TWO_SLOTS, slot("content"), slot("sidebar"));
        // The same file, so only the missing slot on the template can keep the block off the page.
        long one = template(app, "content-only", TWO_SLOTS, slot("content"));
        Object[] blocks = {hero("content", "r", "Stays"), hero("sidebar", "r", "Comes and goes")};
        long page = page(app, "switched", both, blocks);
        assertThat(drawn("/switched")).contains("Stays", "Comes and goes");

        switchTemplate(page, one, blocks);
        assertThat(drawn("/switched")).contains("Stays").doesNotContain("Comes and goes");
        assertThat(storedBlocks(page)).contains("Comes and goes");

        switchTemplate(page, both, blocks);
        assertThat(drawn("/switched")).contains("Stays", "Comes and goes");
    }

    @Test
    void slotsOfFileAndTemplateNeedNotMatch() throws Exception {
        // The file has "sidebar" too, and no "footer".
        long template = template(app, "mismatch", TWO_SLOTS, slot("content"), slot("footer"));
        page(app, "mismatch", template,
                hero("content", "r", "Drawn"), hero("sidebar", "r", "No slot"), hero("footer", "r", "No tag"));

        String body = drawn("/mismatch");

        assertThat(body).contains("Drawn").doesNotContain("No slot", "No tag");
        assertThat(between(body, "<aside>", "</aside>")).isEmpty();
    }

    @Test
    void emptySlotWritesNothing() throws Exception {
        page(app, "empty", template(app, "empty", TWO_SLOTS, slot("content"), slot("sidebar")));

        String body = drawn("/empty");

        assertThat(body).contains("<main></main>", "<aside></aside>");
    }

    /** The tag's name is read as the admin's list of slots reads it: trimmed, and only if it could be a key. A th:if is obeyed. */
    @Test
    void tagWithoutAUsableNameDrawsNothing() throws Exception {
        page(app, "odd-names", template(app, "odd-names", "pages/odd-slots", slot("content")),
                hero("content", "r", "Hello"));

        String body = drawn("/odd-names");

        assertThat(between(body, "<main>", "</main>")).contains("<h2>Hello</h2>");
        assertThat(between(body, "<aside>", "</aside>")).isEmpty();
    }

    @Test
    void unknownBlockIsSkipped() throws Exception {
        long page = page(app, "unknown", template(app, "unknown", TWO_SLOTS, slot("content")),
                hero("content", "r", "Class is gone"), text("content", "r", "<p>Still here</p>"));
        // As if HeroBlock had been removed from the code since.
        int changed = app.getBean(JdbcTemplate.class).update(
                "update aquila_page set blocks = replace(blocks, '\"hero\"', '\"retired\"') where id = ?", page);
        assertThat(changed).isEqualTo(1);
        assertThat(storedBlocks(page)).contains("\"retired\"");

        assertThat(drawn("/unknown")).contains("Still here").doesNotContain("Class is gone");
    }

    @Test
    void lazyDataFromPrepare() throws Exception {
        long other = template(app, "Another Template", TWO_SLOTS);
        page(app, "listed-page", other);
        page(app, "latest", template(app, "latest", "pages/odd-slots", slot("content")),
                Map.of("_type", "latest", "slot", "content", "count", 1),
                hero("content", "r", "After it"));

        String body = drawn("/latest");

        assertThat(body).contains("The latest <span>1</span>", "<li>listed-page (Another Template)</li>", "After it");
        // What one block put, and "block" itself, are gone again in the rest of the page's file.
        assertThat(body).contains("<footer>nothing leaked</footer>");
    }

    @Test
    void imageInAViewIsAnObjectWithAUrl() throws Exception {
        long image = app.getBean(MediaService.class)
                .upload(new MockMultipartFile("file", "dot.png", "image/png", png()), "A \"dot\"").getId();
        page(app, "with-image", template(app, "with-image", TWO_SLOTS, slot("content")),
                Map.of("_type", "hero", "slot", "content", "heading", "Pictured", "image", image));

        String body = drawn("/with-image");

        assertThat(body).containsPattern("<img src=\"[^\"]+\" alt=\"A &quot;dot&quot;\">");
        String src = between(body, "<img src=\"", "\"");
        assertThat(get(app, src).statusCode()).isEqualTo(200);
    }

    @Test
    void linkIsAnAddressOrNullOnceItsTargetIsUnpublished() throws Exception {
        long target = page(app, "target", template(app, "target", TWO_SLOTS));
        page(app, "linking", template(app, "linking", TWO_SLOTS, slot("content")),
                Map.of("_type", "button", "slot", "content", "label", "Go there", "target", target));
        assertThat(drawn("/linking")).contains("<a href=\"/target\">Go there</a>", "<p>on linking</p>")
                .doesNotContain("no target");

        PageApps.unpublish(app, target);

        assertThat(drawn("/linking")).contains("<p>no target</p>").doesNotContain("<a ");
    }

    @Test
    void tagOutsideAPageIsRefusedWithAnExplanation(CapturedOutput output) throws Exception {
        assertThat(get(app, "/plain/view").statusCode()).isEqualTo(500);
        assertThat(output.getAll()).contains("<aquila:slot> only works in a page template");
    }

    @Test
    void siteViewWinsOverTheModulesAtTheSamePath() throws Exception {
        ClassLoader tests = Thread.currentThread().getContextClassLoader();
        URL root = tests.getResource("com/example/pageapp/override/");
        try (var siteFirst = new SiteFirst(root, tests)) {
            // Spring Boot takes the thread's class loader as the site's.
            Thread.currentThread().setContextClassLoader(siteFirst);
            try (var site = PageApps.start(OverrideApp.class)) {
                assertThat(richTextIn(site)).isEqualTo(
                        "<div class=\"block block-rich-text\"><section class=\"site-text\"><p>Hi</p></section></div>");
            } finally {
                Thread.currentThread().setContextClassLoader(tests);
            }
        }
    }

    /** The site's own folder comes before the module's; with or without Boot's check that a view exists. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void siteViewWinsUnderACustomPrefix(boolean check) throws Exception {
        try (var site = PageApps.start(KeptPagesApp.class,
                "spring.thymeleaf.prefix=classpath:/com/example/pageapp/override/templates/",
                "spring.thymeleaf.check-template=" + check)) {
            assertThat(richTextIn(site)).contains("<section class=\"site-text\"><p>Hi</p></section>");
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void moduleViewIsFoundWhateverTheSitesPrefixAndSuffix(boolean check) throws Exception {
        try (var site = PageApps.start(KeptPagesApp.class, "spring.thymeleaf.prefix=classpath:/elsewhere/",
                "spring.thymeleaf.suffix=.htm", "spring.thymeleaf.check-template=" + check)) {
            assertThat(richTextIn(site)).isEqualTo("<div class=\"block block-rich-text\"><p>Hi</p></div>");
        }
    }

    @Test
    void blockThatFailsIsA500WithItsNameInTheLog(CapturedOutput output) throws Exception {
        try (var site = PageApps.start(FailingBlocksApp.class)) {
            long template = template(site, "failing", TWO_SLOTS, slot("content"));
            Map<String, String> failures = Map.of(
                    "throwing", "prepared",
                    "reserved-name", "prepared",
                    "bad-view", "drawn",
                    "nesting", "drawn");
            for (var failure : failures.entrySet()) {
                String block = failure.getKey();
                long page = page(site, block, template,
                        text("content", "r", "<p>fine</p>"),
                        Map.of("_type", block, "_id", "id-of-" + block, "slot", "content"));

                HttpResponse<String> response = get(site, "/" + block);

                assertThat(response.statusCode()).as(block).isEqualTo(500);
                assertThat(response.body()).as(block).doesNotContain("fine", "xxxx");
                assertThat(errorsNaming(output, page)).as(block).singleElement().asString()
                        .endsWith("Page " + page + " (\"" + block + "\"): the block \"" + block + "\" (id-of-" + block
                                + ") could not be " + failure.getValue());
            }
            assertThat(output.getAll()).contains("the block's prepare went wrong", "noSuchField",
                    "\"block\" is a name the module uses itself", "a block's view can't have slots");

            // A failing block that no slot of the template shows is never prepared.
            page(site, "hidden", template, Map.of("_type", "throwing", "slot", "sidebar"));
            assertThat(get(site, "/hidden").statusCode()).isEqualTo(200);
        }
    }

    // ---- making templates and pages -----------------------------------------------------------------------------

    private static Map<String, Object> slot(String key, Object... rows) {
        return Map.of("key", key, "blocks", List.of(rows));
    }

    private static Map<String, Object> row(String id, String block, String cssClass) {
        return cssClass == null ? Map.of("_id", id, "block", block)
                : Map.of("_id", id, "block", block, "cssClass", cssClass);
    }

    private static Map<String, Object> hero(String slot, String source, String heading) {
        return Map.of("_type", "hero", "slot", slot, "source", source, "heading", heading);
    }

    private static Map<String, Object> text(String slot, String source, String html) {
        return Map.of("_type", "rich-text", "slot", slot, "source", source, "text", html);
    }

    private static long template(ApplicationContext site, String name, String file, Object... slots) {
        return PageApps.createTemplate(site, Map.of("name", name, "file", file, "slots", List.of(slots)));
    }

    private static void updateTemplate(long id, String name, String file, Object... slots) {
        PageApps.updateTemplate(app, id, Map.of("name", name, "file", file, "slots", List.of(slots)));
    }

    /** Published, with its slug as its title. */
    private static long page(ApplicationContext site, String slug, long template, Object... blocks) {
        long id = PageApps.createPage(site, slug,
                Map.of("title", slug, "template", template, "blocks", List.of(blocks)));
        PageApps.publish(site, id);
        return id;
    }

    private static void switchTemplate(long page, long template, Object... blocks) {
        PageApps.update(app, page, Map.of("title", "switched", "template", template, "blocks", List.of(blocks)));
        PageApps.publish(app, page);
    }

    private static String storedBlocks(long page) {
        return app.getBean(JdbcTemplate.class)
                .queryForObject("select blocks from aquila_page where id = ?", String.class, page);
    }

    /** What the site draws in a slot that holds one rich-text block, "Hi". */
    private static String richTextIn(ApplicationContext site) throws Exception {
        page(site, "text", template(site, "text", "pages/one-slot", slot("content")),
                text("content", "r", "<p>Hi</p>"));
        HttpResponse<String> response = get(site, "/text");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return between(response.body(), "<body>", "</body>").replaceAll("\\s*\\n\\s*", "");
    }

    // ---- reading the answers ------------------------------------------------------------------------------------

    private static String drawn(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = get(app, path);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response.body();
    }

    private static HttpResponse<String> get(ApplicationContext site, String path)
            throws IOException, InterruptedException {
        return CLIENT.send(HttpRequest.newBuilder(URI.create(PageApps.baseUrl(site)).resolve(path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String between(String text, String start, String end) {
        assertThat(text).contains(start);
        int from = text.indexOf(start) + start.length();
        return text.substring(from, text.indexOf(end, from));
    }

    private static List<String> errorsNaming(CapturedOutput output, long pageId) {
        return output.getAll().lines()
                .filter(line -> line.contains("ERROR") && line.contains("Page " + pageId + " ")).toList();
    }

    private static byte[] png() throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    /** A classpath with one folder in front, as a packaged site's own files come before those in its jars. */
    private static final class SiteFirst extends URLClassLoader {

        SiteFirst(URL root, ClassLoader rest) {
            super(new URL[] {root}, rest);
        }

        @Override
        public URL getResource(String name) {
            URL own = findResource(name);
            return own != null ? own : super.getResource(name);
        }

        @Override
        public Enumeration<URL> getResources(String name) throws IOException {
            URL own = findResource(name);
            Stream<URL> rest = Collections.list(getParent().getResources(name)).stream();
            return Collections.enumeration(
                    own == null ? rest.toList() : Stream.concat(Stream.of(own), rest).toList());
        }
    }
}
