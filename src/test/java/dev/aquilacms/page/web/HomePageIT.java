package dev.aquilacms.page.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.kept.KeptPagesApp;
import com.example.pageapp.root.RootControllerApp;
import com.example.pageapp.rootview.RootViewApp;
import com.example.pageapp.welcome.WelcomePagesApp;
import dev.aquilacms.cms.controller.dto.BulkRequest;
import dev.aquilacms.cms.controller.dto.ItemRequest;
import dev.aquilacms.cms.items.BulkService;
import dev.aquilacms.cms.items.RevisionService;
import dev.aquilacms.cms.types.CmsTypeRegistry;
import dev.aquilacms.page.AdminSession;
import dev.aquilacms.page.PageApps;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The page at {@code /}: which one it is, and when the tick moves. Tests share one site, emptied before each. */
@ExtendWith(OutputCaptureExtension.class)
class HomePageIT {

    // Doesn't follow redirects (the JDK's default), so a test sees the 302 itself.
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private static ConfigurableApplicationContext app;

    @BeforeAll
    static void start() {
        app = PageApps.start(KeptPagesApp.class);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @BeforeEach
    void noPages() {
        jdbc().update("delete from cms_revision");
        jdbc().update("delete from aquila_page");
    }

    @Test
    void tickedPublishedPageAnswersAtRoot() throws Exception {
        assertThat(get("/").statusCode()).isEqualTo(404);

        published(app, "welcome", form("Welcome", true));

        HttpResponse<String> response = get("/");
        assertThat(response.statusCode()).isEqualTo(200);
        // The address is what the view got from pageUrls.of(page).
        assertThat(response.body()).contains("<h1>Welcome</h1>", "address: <span>/</span>");
        assertThat(response.headers().firstValue("X-Site")).as("the site's interceptors run").hasValue("kept");
        PageUrls urls = app.getBean(PageUrls.class);
        assertThat(urls.of(urls.home().orElseThrow())).isEqualTo("/");

        HttpResponse<String> head = send(app, "HEAD", "/");
        assertThat(head.statusCode()).isEqualTo(200);
        assertThat(head.body()).isEmpty();
        assertThat(send(app, "POST", "/").statusCode()).isEqualTo(404);
    }

    @Test
    void itsSlugRedirectsToRoot() throws Exception {
        published(app, "welcome", form("Welcome", true));

        for (String method : new String[] {"GET", "HEAD"}) {
            HttpResponse<String> response = send(app, method, "/welcome");
            assertThat(response.statusCode()).as(method).isEqualTo(302);
            assertThat(response.headers().firstValue("Location")).as(method).hasValue("/");
        }
    }

    @Test
    void redirectStaysInsideTheContextPath() throws Exception {
        try (var site = PageApps.start(KeptPagesApp.class, "server.servlet.context-path=/shop")) {
            published(site, "welcome", form(site, "Welcome", true));

            assertThat(get(site, "/shop/welcome").headers().firstValue("Location")).hasValue("/shop/");
            assertThat(get(site, "/shop/").body()).contains("<h1>Welcome</h1>");
        }
    }

    @Test
    void homePageWinsOverTheWelcomePage() throws Exception {
        try (var site = PageApps.start(WelcomePagesApp.class)) {
            published(site, "welcome", form(site, "Our home", true));

            assertThat(get(site, "/").body()).contains("<h1>Our home</h1>").doesNotContain("own welcome page");
        }
    }

    @Test
    void withoutAHomePageTheWelcomePageIsServed() throws Exception {
        try (var site = PageApps.start(WelcomePagesApp.class)) {
            published(site, "about", form(site, "About", false));

            assertThat(get(site, "/").body()).contains("The site's own welcome page");
        }
    }

    @Test
    void siteControllerOnRootStillWins() throws Exception {
        try (var site = PageApps.start(RootControllerApp.class)) {
            published(site, "welcome", form(site, "Our home", true));

            assertThat(get(site, "/").body()).isEqualTo("the site's own front page");
        }
    }

    @Test
    void siteViewControllerOnRootStillWins() throws Exception {
        try (var site = PageApps.start(RootViewApp.class)) {
            published(site, "welcome", form(site, "Our home", true));

            HttpResponse<String> response = get(site, "/");
            assertThat(response.statusCode()).isEqualTo(302);
            assertThat(response.headers().firstValue("Location").orElseThrow()).endsWith("/start");
        }
    }

    @Test
    void homePageThatFailsToDrawIsA500AndLogged(CapturedOutput output) throws Exception {
        long id = published(app, "welcome", Map.of("title", "Broken",
                "template", PageApps.createTemplate(app, "Broken Home", "pages/broken-view"), "homePage", true));

        assertThat(get("/").statusCode()).isEqualTo(500);
        assertThat(output.getAll().lines().filter(line -> line.contains("ERROR") && line.contains("Page " + id + " ")))
                .singleElement().asString().endsWith(
                        "Page " + id + " (\"welcome\") could not be drawn by its template \"Broken Home\"");
    }

    @Test
    void tickingADraftChangesNothing() throws Exception {
        long a = published(app, "a", form("Page A", true));
        long b = PageApps.createPage(app, "b", form("Page B", false));

        PageApps.update(app, b, form("Page B", true));

        assertThat(get("/").body()).contains("<h1>Page A</h1>");
        assertThat(ticked(a)).isTrue();
    }

    @Test
    void aTickSavedAsAPendingEditChangesNothing() throws Exception {
        long a = published(app, "a", form("Page A", true));
        long b = published(app, "b", form("Page B", false));

        PageApps.update(app, b, form("Page B", true));

        assertThat(get("/").body()).contains("<h1>Page A</h1>");
        assertThat(ticked(a)).isTrue();
        assertThat(ticked(b)).isFalse();
    }

    @Test
    void publishingASecondTickedPageMovesTheTick() throws Exception {
        long a = published(app, "a", form("Page A", true));

        published(app, "b", form("Page B", true)); // a draft that goes live

        assertThat(get("/").body()).contains("<h1>Page B</h1>");
        assertThat(ticked(a)).isFalse();
        assertThat(get("/a").statusCode()).isEqualTo(200);
        assertThat(get("/b").statusCode()).isEqualTo(302);

        PageApps.update(app, a, form("Page A", true));
        PageApps.publish(app, a); // a pending edit that goes live, on a page first published before B

        assertThat(get("/").body()).contains("<h1>Page A</h1>");
        assertThat(get("/b").statusCode()).isEqualTo(200);
    }

    @Test
    void theOldHomePagesPendingEditLosesTheTick() throws Exception {
        long a = published(app, "a", form("Page A", true));
        PageApps.update(app, a, form("New", true));

        published(app, "b", form("Page B", true));
        PageApps.publish(app, a);

        assertThat(get("/").body()).contains("<h1>Page B</h1>");
        assertThat(get("/a").body()).contains("<h1>New</h1>");
        assertThat(ticked(a)).isFalse();
    }

    @Test
    void theOldHomePagesPendingEditThatOnlyTickedIsDropped() {
        long a = published(app, "a", form("Page A", false));
        PageApps.update(app, a, form("Page A", true));
        // Ticked on the live row too, outside the CMS, which itself never keeps an edit equal to the live row.
        jdbc().update("update aquila_page set home_page = true where id = ?", a);

        long b = published(app, "b", form("Page B", true));

        assertThat(ticked(a)).isFalse();
        assertThat(pending(a)).isEmpty();

        // The same when the old home page's edit was to untick it: that has now happened.
        PageApps.update(app, b, form("Page B", false));
        published(app, "c", form("Page C", true));

        assertThat(ticked(b)).isFalse();
        assertThat(pending(b)).isEmpty();
    }

    @Test
    void republishingTheHomePageLeavesWaitingTicksAlone() throws Exception {
        long a = published(app, "a", form("Page A", true));
        long c = PageApps.createPage(app, "c", form("Page C", true));
        long b = published(app, "b", form("Page B", false));
        PageApps.update(app, b, form("Page B", true));

        PageApps.update(app, a, form("Page A, corrected", true));
        PageApps.publish(app, a);

        assertThat(get("/").body()).contains("<h1>Page A, corrected</h1>");
        assertThat(ticked(c)).isTrue();
        assertThat(pending(b).orElseThrow().data()).containsEntry("homePage", true);

        PageApps.publish(app, b);
        assertThat(get("/").body()).contains("<h1>Page B</h1>");
        assertThat(ticked(a)).isFalse();
    }

    @Test
    void aTickWaitingOnADraftWinsWhenPublished() throws Exception {
        long a = published(app, "a", form("Page A", true));
        long c = PageApps.createPage(app, "c", form("Page C", true));

        PageApps.publish(app, c);

        assertThat(get("/").body()).contains("<h1>Page C</h1>");
        assertThat(ticked(a)).isFalse();
    }

    @Test
    void anInvalidOldHomePageDoesNotBlockTheNewOne() throws Exception {
        long a = published(app, "a", form("Page A", true));
        PageApps.update(app, a, form("Page A, edited", true));
        // As if the row were older than the rule that a title is required.
        jdbc().update("update aquila_page set title = '', updated_at = ? where id = ?",
                Timestamp.from(Instant.parse("2026-01-01T00:00:00Z")), a);

        published(app, "b", form("Page B", true));

        assertThat(get("/").body()).contains("<h1>Page B</h1>");
        assertThat(ticked(a)).isFalse();
        assertThat(pending(a).orElseThrow().data()).containsEntry("homePage", false);
        assertThat(jdbc().queryForObject("select updated_at from aquila_page where id = ?", Timestamp.class, a)
                .toInstant()).isAfter(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void publishingATrashedTickedPageMovesNothing() throws Exception {
        long a = published(app, "a", form("Page A", true));
        long b = PageApps.createPage(app, "b", form("Page B", true));
        PageApps.trash(app, b);

        PageApps.publish(app, b);

        assertThat(get("/").body()).contains("<h1>Page A</h1>");
        assertThat(ticked(a)).isTrue();
    }

    @Test
    void restoringAnOldHomePageDoesNotTakeTheHomePageBack() throws Exception {
        // B is published first, so that by publishing date alone A would win.
        long b = published(app, "b", form("Page B", false));
        long a = published(app, "a", form("Page A", true));
        PageApps.trash(app, a);
        PageApps.update(app, b, form("Page B", true));
        PageApps.publish(app, b);

        PageApps.restore(app, a);

        assertThat(get("/").body()).contains("<h1>Page B</h1>");
        assertThat(ticked(a)).isFalse();
        assertThat(get("/a").statusCode()).isEqualTo(200);
    }

    @Test
    void restoringTheHomePageBringsItBackWhenNoOtherWasPublished() throws Exception {
        long a = published(app, "a", form("Page A", true));
        PageApps.trash(app, a);
        assertNoHomePage();

        PageApps.restore(app, a);

        assertThat(get("/").body()).contains("<h1>Page A</h1>");
    }

    @Test
    void bulkPublishingSeveralTickedPagesLeavesOneTick() throws Exception {
        long a = published(app, "a", form("Page A", true));
        long b = PageApps.createPage(app, "b", form("Page B", true));
        long c = PageApps.createPage(app, "c", form("Page C", true));

        app.getBean(BulkService.class).run("page", new BulkRequest("publish", List.of(c, b)));

        assertThat(get("/").body()).contains("<h1>Page B</h1>");
        assertThat(ticked(a)).isFalse();
        assertThat(ticked(b)).isTrue();
        assertThat(ticked(c)).isFalse();
    }

    @Test
    void publishingAnUntickedPageLeavesTheTickAlone() throws Exception {
        published(app, "a", form("Page A", true));

        published(app, "b", form("Page B", false));

        assertThat(get("/").body()).contains("<h1>Page A</h1>");
    }

    @Test
    void unpublishingOrTrashingTheHomePageLeavesNone() throws Exception {
        published(app, "other", form("Other", false));
        long first = published(app, "first", form("First", true));
        PageApps.unpublish(app, first);
        assertNoHomePage();

        long second = published(app, "second", form("Second", true));
        assertThat(get("/").statusCode()).isEqualTo(200);
        PageApps.trash(app, second);
        assertNoHomePage();
    }

    @Test
    void twoTickedPagesServeTheMostRecentlyPublished() throws Exception {
        long older = published(app, "older", form("Older", false));
        long newer = published(app, "newer", form("Newer", false));
        long undated = published(app, "undated", form("Undated", false));
        jdbc().update("update aquila_page set home_page = true");
        // The later date on the lower id, so the order of the rows can't give the right answer by chance.
        publishedAt(older, Instant.parse("2026-03-01T00:00:00Z"));
        publishedAt(newer, Instant.parse("2026-02-01T00:00:00Z"));
        jdbc().update("update aquila_page set published_at = null where id = ?", undated);

        HttpResponse<String> response = get("/");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("<h1>Older</h1>");
        assertThat(get("/older").statusCode()).isEqualTo(302);
        // The others aren't the home page, whatever their box says, so they keep their own address.
        assertThat(get("/newer").body()).contains("<h1>Newer</h1>", "address: <span>/newer</span>");
    }

    @Test
    void homePageColumnIsListed() throws Exception {
        String type = AdminSession.login(PageApps.baseUrl(app)).get("/cms/api/admin/types/page").body();

        JsonNode homePage = JsonMapper.builder().build().readTree(type).get("fields").valueStream()
                .filter(field -> field.get("key").asString().equals("homePage")).findFirst().orElseThrow();
        assertThat(homePage.get("listed").asBoolean()).isTrue();
        assertThat(homePage.get("label").asString()).isEqualTo("Home page?");
    }

    /** {@code /} is the site's ordinary 404 again, and no page anyone can visit is ticked. */
    private static void assertNoHomePage() throws Exception {
        assertThat(get("/").statusCode()).isEqualTo(404);
        assertThat(jdbc().queryForObject("select count(*) from aquila_page where home_page"
                + " and status = 'PUBLISHED' and deleted_at is null", Integer.class)).isZero();
    }

    private static Map<String, Object> form(String title, boolean homePage) {
        return form(app, title, homePage);
    }

    private static Map<String, Object> form(ApplicationContext site, String title, boolean homePage) {
        return Map.of("title", title, "template", PageApps.contentTemplate(site), "homePage", homePage);
    }

    private static long published(ApplicationContext site, String slug, Map<String, Object> form) {
        long id = PageApps.createPage(site, slug, form);
        PageApps.publish(site, id);
        return id;
    }

    private static Optional<ItemRequest> pending(long id) {
        return app.getBean(RevisionService.class).pending(app.getBean(CmsTypeRegistry.class).get("page"), id);
    }

    private static boolean ticked(long id) {
        return jdbc().queryForObject("select home_page from aquila_page where id = ?", Boolean.class, id);
    }

    private static void publishedAt(long id, Instant when) {
        jdbc().update("update aquila_page set published_at = ? where id = ?", Timestamp.from(when), id);
    }

    private static JdbcTemplate jdbc() {
        return app.getBean(JdbcTemplate.class);
    }

    private static HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return get(app, path);
    }

    private static HttpResponse<String> get(ApplicationContext site, String path)
            throws IOException, InterruptedException {
        return send(site, "GET", path);
    }

    private static HttpResponse<String> send(ApplicationContext site, String method, String path)
            throws IOException, InterruptedException {
        return CLIENT.send(HttpRequest.newBuilder(URI.create(PageApps.baseUrl(site) + path))
                .method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }
}
