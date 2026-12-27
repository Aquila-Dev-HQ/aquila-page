package dev.aquilacms.page.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.kept.KeptPagesApp;
import com.example.pageapp.locked.LockedPagesApp;
import com.example.pageapp.welcome.WelcomePagesApp;
import dev.aquilacms.page.PageApps;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * What a visitor gets, over real HTTP, from sites with published pages. Tests share one site, which has one published
 * page, "about"; a test that needs another uses its own slug.
 */
@ExtendWith(OutputCaptureExtension.class)
class PageServingIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private static ConfigurableApplicationContext app;

    @BeforeAll
    static void start() {
        app = PageApps.start(KeptPagesApp.class);
        publishedPage(app, "about", "About our company");
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @Test
    void publishedPageIsServed() throws Exception {
        HttpResponse<String> response = get("/about");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/html;charset=UTF-8");
        assertThat(response.body()).contains("<h1>About our company</h1>", "drawn by content.html");
    }

    @Test
    void siteControllerWinsOverAPage() throws Exception {
        publishedPage(app, "taken", "A page nobody sees");

        assertThat(get("/taken").body()).isEqualTo("taken by the site");
    }

    @Test
    void staticFilesAreStillServed() throws Exception {
        HttpResponse<String> icon = get("/favicon.ico");
        assertThat(icon.statusCode()).isEqualTo(200);
        assertThat(icon.headers().firstValue("Content-Type").orElseThrow()).startsWith("image/");

        HttpResponse<String> notes = get("/notes.txt");
        assertThat(notes.statusCode()).isEqualTo(200);
        assertThat(notes.body()).isEqualTo("plain notes\n");
    }

    @Test
    void unknownSlugIsTheSitesOwn404() throws Exception {
        try (var without = PageApps.start(KeptPagesApp.class, "aquila.page.enabled=false")) {
            HttpResponse<String> expected = get(without, "/nope");
            HttpResponse<String> actual = get("/nope");

            assertThat(actual.statusCode()).isEqualTo(404).isEqualTo(expected.statusCode());
            assertThat(withoutTime(actual)).isEqualTo(withoutTime(expected));
        }
    }

    @Test
    void draftAndTrashedPagesAreNotServed() throws Exception {
        long id = PageApps.createPage(app, "not-live",
                Map.of("title", "Not live", "template", PageApps.contentTemplate(app)));
        assertThat(get("/not-live").statusCode()).isEqualTo(404);

        PageApps.publish(app, id);
        assertThat(get("/not-live").statusCode()).isEqualTo(200);

        PageApps.trash(app, id);
        assertThat(get("/not-live").statusCode()).isEqualTo(404);
    }

    @Test
    void pendingEditIsNotShownUntilPublish() throws Exception {
        long id = publishedPage(app, "edited", "Old title");

        PageApps.update(app, id, Map.of("title", "New title", "template", PageApps.contentTemplate(app)));
        assertThat(get("/edited").body()).contains("Old title").doesNotContain("New title");

        PageApps.publish(app, id);
        assertThat(get("/edited").body()).contains("New title").doesNotContain("Old title");
    }

    @Test
    void headAnswersWithoutABody() throws Exception {
        HttpResponse<String> response = send(app, "HEAD", "/about");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/html;charset=UTF-8");
        assertThat(response.body()).isEmpty();
    }

    @Test
    void longPageIsServedComplete() throws Exception {
        publishedPage(app, "long", "Long", PageApps.createTemplate(app, "Long Page", "pages/long"));

        HttpResponse<String> response = get("/long");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/html;charset=UTF-8");
        assertThat(response.body()).contains("x".repeat(150_000) + " à la fin</p>").endsWith("</html>\n");
        long length = response.body().getBytes(StandardCharsets.UTF_8).length;
        assertThat(response.headers().firstValueAsLong("Content-Length")).hasValue(length);

        HttpResponse<String> head = send(app, "HEAD", "/long");
        assertThat(head.statusCode()).isEqualTo(200);
        assertThat(head.headers().firstValueAsLong("Content-Length")).hasValue(length);
        assertThat(head.body()).isEmpty();
    }

    @Test
    void postIsNotAPageRequest() throws Exception {
        HttpResponse<String> toAPage = send(app, "POST", "/about");
        HttpResponse<String> toNothing = send(app, "POST", "/nope");

        // The page makes no difference: the answer is the one for any address without a route.
        assertThat(toAPage.statusCode()).isEqualTo(404).isEqualTo(toNothing.statusCode());
    }

    @Test
    void controllerAddsToTheModel() throws Exception {
        publishedPage(app, "prepared", "Our shop", PageApps.createTemplate(app,
                Map.of("name", "Preparing Page", "file", "pages/preparing", "controller", "greeting-data")));

        assertThat(get("/prepared").body()).contains("<p>Welcome to Our shop</p>");
    }

    @Test
    void pageUrlsAreAvailableToTheView() throws Exception {
        assertThat(get("/about").body()).contains("address: <span>/about</span>");
    }

    @Test
    void siteInterceptorsRunForPages() throws Exception {
        assertThat(get("/hello").headers().firstValue("X-Site")).hasValue("kept");
        assertThat(get("/about").headers().firstValue("X-Site")).hasValue("kept");
    }

    @Test
    void pageWhoseTemplateFileIsGoneIsA500AndLogged(CapturedOutput output) throws Exception {
        long template = PageApps.createTemplate(app, "Lost Page", "pages/landing");
        long id = publishedPage(app, "orphan", "Orphan", template);
        assertThat(get("/orphan").statusCode()).isEqualTo(200);
        templateColumn(template, "file", "pages/gone");

        assertThat(get("/orphan").statusCode()).isEqualTo(500);
        assertThat(output.getAll().lines().filter(line -> line.contains("ERROR"))).singleElement().asString()
                .endsWith("Page " + id + " (\"orphan\") uses the template \"Lost Page\", whose file \"pages/gone\" "
                        + "does not exist");
        assertThat(get("/about").statusCode()).isEqualTo(200);
    }

    /** A view that exists, but is not one a template may name. */
    @Test
    void viewOutsideThePagesFolderIsNotATemplateFile(CapturedOutput output) throws Exception {
        long template = PageApps.createTemplate(app, "Block As Page", "pages/landing");
        publishedPage(app, "block-as-page", "Block as page", template);
        templateColumn(template, "file", "blocks/rich-text");

        assertThat(get("/block-as-page").statusCode()).isEqualTo(500);
        assertThat(output.getAll()).contains("whose file \"blocks/rich-text\" does not exist");
    }

    @Test
    void pageWhoseTemplateFileIsGoneCanBeUnpublished() throws Exception {
        long template = PageApps.createTemplate(app, "Take Down", "pages/landing");
        long id = publishedPage(app, "take-down", "Take down", template);
        templateColumn(template, "file", "pages/gone");
        assertThat(get("/take-down").statusCode()).isEqualTo(500);

        PageApps.unpublish(app, id);

        assertThat(get("/take-down").statusCode()).isEqualTo(404);
    }

    @Test
    void pageWhoseControllerIsGoneIsStillDrawnWithAWarning(CapturedOutput output) throws Exception {
        long template = PageApps.createTemplate(app, "No Controller", "pages/landing");
        long id = publishedPage(app, "no-controller", "Drawn anyway", template);
        templateColumn(template, "controller", "gone-data");

        HttpResponse<String> response = get("/no-controller");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("<h1>Drawn anyway</h1>");
        assertThat(output.getAll().lines().filter(line -> line.contains("WARN") && line.contains("Page " + id + " ")))
                .singleElement().asString()
                .endsWith("Page " + id + " (\"no-controller\") uses the template \"No Controller\", whose controller "
                        + "\"gone-data\" does not exist; the page is drawn without its data");
    }

    @Test
    void oddPathsFallThrough() throws Exception {
        Map<String, Integer> answers = new LinkedHashMap<>();
        for (String path : List.of("/About", "/about/", "/a%2Fb", "/about/team", "/..", "/" + "a".repeat(200),
                "/%61bout", "/about;x=1", "/a%00b")) {
            HttpResponse<String> response = get(path);
            answers.put(path, response.statusCode());
            if (response.statusCode() != 200) {
                assertThat(response.body()).as(path).doesNotContain("About our company");
            }
        }

        assertThat(answers).containsExactlyInAnyOrderEntriesOf(Map.of(
                "/About", 404,
                "/about/", 404,
                "/a%2Fb", 400,
                "/about/team", 404,
                "/..", 400,
                "/" + "a".repeat(200), 404,
                // Only another spelling of /about, and Spring's own routes match it too.
                "/%61bout", 200,
                "/about;x=1", 400,
                "/a%00b", 400));
    }

    @Test
    void pageWithSlugOfASiteRouteIsNeverShown() throws Exception {
        HttpResponse<String> before = get("/cms");

        publishedPage(app, "cms", "Not the CMS");
        publishedPage(app, "hello", "Not the site");

        HttpResponse<String> after = get("/cms");
        assertThat(after.statusCode()).isEqualTo(before.statusCode());
        assertThat(after.body()).isEqualTo(before.body()).doesNotContain("Not the CMS");
        assertThat(get("/cms/admin/").statusCode()).isEqualTo(200);
        assertThat(app.getBean(PageUrls.class).find("/cms")).isEmpty();

        assertThat(get("/hello").body()).isEqualTo("hello from the site");
    }

    @Test
    void welcomePageIsStillServed() throws Exception {
        try (var site = PageApps.start(WelcomePagesApp.class)) {
            publishedPage(site, "about", "About");

            assertThat(get(site, "/").body()).contains("The site's own welcome page");
            assertThat(get(site, "/about").statusCode()).isEqualTo(200);
        }
    }

    @Test
    void controllerThatThrowsIsA500ForThatPageOnly(CapturedOutput output) throws Exception {
        long id = publishedPage(app, "throwing", "Throwing", PageApps.createTemplate(app,
                Map.of("name", "Throwing Page", "file", "pages/content", "controller", "throwing-data")));

        assertThat(get("/throwing").statusCode()).isEqualTo(500);
        assertThat(errorsNaming(output, id)).singleElement().asString().endsWith(
                "Page " + id + " (\"throwing\") could not be prepared by the controller "
                        + "\"throwing-data\" of its template \"Throwing Page\"");
        assertThat(output.getAll()).contains("java.lang.IllegalStateException: prepare went wrong");
        assertThat(get("/about").statusCode()).isEqualTo(200);
    }

    // The view writes 100,000 characters before it fails; none of them may have been sent by then.
    @Test
    void viewThatFailsIsA500ForThatPageOnly(CapturedOutput output) throws Exception {
        long id = publishedPage(app, "broken-view", "Broken view",
                PageApps.createTemplate(app, "Broken View Page", "pages/broken-view"));

        assertThat(get("/broken-view").statusCode()).isEqualTo(500);
        assertThat(errorsNaming(output, id)).singleElement().asString().endsWith(
                "Page " + id + " (\"broken-view\") could not be drawn by its template \"Broken View Page\"");
        assertThat(get("/about").statusCode()).isEqualTo(200);
    }

    @Test
    void pagesFollowTheSitesSecurityRules() throws Exception {
        try (var locked = PageApps.start(LockedPagesApp.class)) {
            publishedPage(locked, "about", "Members only");

            HttpResponse<String> response = get(locked, "/about");

            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.body()).doesNotContain("Members only");
        }
    }

    private static Stream<String> errorsNaming(CapturedOutput output, long pageId) {
        return output.getAll().lines().filter(line -> line.contains("ERROR") && line.contains("Page " + pageId + " "));
    }

    /** Writes the row directly, as if the file or class had since been removed: the CMS itself refuses such a value. */
    private static void templateColumn(long template, String column, String value) {
        app.getBean(JdbcTemplate.class)
                .update("update aquila_page_template set " + column + " = ? where id = ?", value, template);
    }

    private static long publishedPage(ApplicationContext site, String slug, String title) {
        return publishedPage(site, slug, title, PageApps.contentTemplate(site));
    }

    private static long publishedPage(ApplicationContext site, String slug, String title, long template) {
        long id = PageApps.createPage(site, slug, Map.of("title", title, "template", template));
        PageApps.publish(site, id);
        return id;
    }

    private static HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return get(app, path);
    }

    private static HttpResponse<String> get(ApplicationContext site, String path)
            throws IOException, InterruptedException {
        return send(site, "GET", path);
    }

    /** Accepts anything, so Spring Boot's error answers come as JSON, which is easy to compare. */
    private static HttpResponse<String> send(ApplicationContext site, String method, String path)
            throws IOException, InterruptedException {
        return CLIENT.send(HttpRequest.newBuilder(URI.create(PageApps.baseUrl(site) + path))
                .method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }

    /** An error answer's body, less the moment it was made. */
    private static JsonNode withoutTime(HttpResponse<String> response) {
        ObjectNode body = (ObjectNode) JSON.readTree(response.body());
        assertThat(body.remove("timestamp")).isNotNull();
        return body;
    }
}
