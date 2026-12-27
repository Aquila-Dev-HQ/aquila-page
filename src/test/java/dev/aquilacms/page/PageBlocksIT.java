package dev.aquilacms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.blocks.BlocksApp;
import com.example.pageapp.extended.ExtendedPagesApp;
import com.example.pageapp.replaced.ReplacedPagesApp;
import dev.aquilacms.cms.service.MediaService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A page's blocks in what the CMS does with every field: drafts, "in use" and the public API, and in a site with its own
 * page class or with fields added to the page. Saved and published through the admin API, as the editor does it. Tests
 * share one site; each makes its own page.
 */
class PageBlocksIT {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String PAGES = "/cms/api/admin/types/page/items";

    private static ConfigurableApplicationContext app;
    private static AdminSession admin;
    private static long template;

    @BeforeAll
    static void start() throws Exception {
        app = PageApps.start(BlocksApp.class);
        admin = AdminSession.login(PageApps.baseUrl(app));
        template = twoSlots(app);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @Test
    void aBlockAddedToAPublishedPageIsNotLiveUntilPublish() throws Exception {
        long id = published("pending", text("one", "Already live"));

        save(admin, id, form("pending", text("one", "Already live"), text("two", "Just added")));

        assertThat(drawn(app, "/pending")).contains("Already live").doesNotContain("Just added");
        assertThat(ids(publicBlocks(app, "pending"))).containsExactly("one");
        // The editor shows the pending edit.
        JsonNode item = item(admin, id);
        assertThat(item.get("hasPendingRevision").asBoolean()).isTrue();
        assertThat(ids(item.get("data").get("blocks"))).containsExactly("one", "two");

        act(admin, id, "publish");

        assertThat(drawn(app, "/pending")).contains("Already live", "Just added");
        assertThat(ids(publicBlocks(app, "pending"))).containsExactly("one", "two");
    }

    @Test
    void discardRemovesIt() throws Exception {
        long id = published("discarded", text("one", "Already live"));
        save(admin, id, form("discarded", text("one", "Already live"), text("two", "Thrown away")));

        act(admin, id, "discard");

        JsonNode item = item(admin, id);
        assertThat(item.get("hasPendingRevision").asBoolean()).isFalse();
        assertThat(ids(item.get("data").get("blocks"))).containsExactly("one");
        assertThat(drawn(app, "/discarded")).contains("Already live").doesNotContain("Thrown away");
    }

    @Test
    void anImageUsedOnlyInABlockCannotBeDeleted() throws Exception {
        long image = upload(app);
        long id = published("pictured",
                Map.of("_type", "hero", "slot", "content", "heading", "Pictured", "image", image));
        String media = "/cms/api/admin/media/" + image;

        HttpResponse<String> refused = admin.delete(media);

        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(409);
        assertThat(refused.body()).contains("Can't delete dot.png: 1 page refers to it.");

        // The block is gone from the pending edit only, so the live page still draws the image.
        save(admin, id, form("pictured"));
        assertThat(admin.delete(media).statusCode()).isEqualTo(409);

        act(admin, id, "publish");

        HttpResponse<String> deleted = admin.delete(media);
        assertThat(deleted.statusCode()).as(deleted.body()).isEqualTo(204);
    }

    @Test
    void publicApi() throws Exception {
        long image = upload(app);
        long target = published("target");
        long id = published("public",
                Map.of("_type", "hero", "_id", "h", "slot", "content", "source", "large", "heading", "Hello",
                        "image", image),
                Map.of("_type", "latest", "_id", "gone", "slot", "content", "source", "new", "count", 2),
                Map.of("_type", "button", "_id", "b", "slot", "sidebar", "source", "go", "label", "Go there",
                        "target", target),
                Map.of("_type", "rich-text", "_id", "t", "slot", "content", "source", "text", "text", "<p>Text</p>"));
        // As if the class of the "latest" block had been removed from the code since.
        assertThat(app.getBean(JdbcTemplate.class).update(
                "update aquila_page set blocks = replace(blocks, '\"latest\"', '\"retired\"') where id = ?", id))
                .isEqualTo(1);

        HttpResponse<String> response = get(app, "/cms/api/content/page/public");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode data = JSON.readTree(response.body()).get("data");
        // The template's type is not public, so neither is the link to it.
        assertThat(data.propertyNames()).containsExactlyInAnyOrder("title", "blocks", "homePage");

        JsonNode blocks = data.get("blocks");
        assertThat(ids(blocks)).containsExactly("h", "b", "t");
        assertThat(blocks.valueStream().map(b -> b.get("_type").asString()))
                .containsExactly("hero", "button", "rich-text");
        assertThat(blocks.valueStream().map(b -> b.get("slot").asString()))
                .containsExactly("content", "sidebar", "content");
        assertThat(blocks.valueStream().map(b -> b.get("source").asString()))
                .containsExactly("large", "go", "text");

        JsonNode hero = blocks.get(0);
        assertThat(hero.propertyNames())
                .containsExactlyInAnyOrder("_type", "_id", "slot", "source", "heading", "image");
        assertThat(hero.get("heading").asString()).isEqualTo("Hello");
        assertThat(hero.get("image").get("url").asString()).contains("/cms/media/" + image + "/");
        assertThat(blocks.get(1).propertyNames())
                .containsExactlyInAnyOrder("_type", "_id", "slot", "source", "label", "target");
        assertThat(blocks.get(1).get("target").get("slug").asString()).isEqualTo("target");
        assertThat(blocks.get(2).propertyNames()).containsExactlyInAnyOrder("_type", "_id", "slot", "source", "text");
        assertThat(blocks.get(2).get("text").asString()).isEqualTo("<p>Text</p>");
    }

    @Test
    void aReplacedPageHasBlocks() throws Exception {
        try (var site = PageApps.start(ReplacedPagesApp.class, "spring.flyway.enabled=true")) {
            storesABlock(site, "site_page");
        }
    }

    @Test
    void anExtendedPageHasBlocks() throws Exception {
        try (var site = PageApps.start(ExtendedPagesApp.class, "spring.flyway.enabled=true")) {
            storesABlock(site, "aquila_page");
        }
    }

    /**
     * Saves a new page with a block through the admin API, edits and publishes it, and reads the block back from the
     * admin, the page's table, the public API and the drawn page.
     */
    private static void storesABlock(ApplicationContext site, String table) throws Exception {
        AdminSession editor = AdminSession.login(PageApps.baseUrl(site));
        Map<String, Object> page = Map.of("title", "Own", "template", twoSlots(site),
                "blocks", List.of(text("one", "First words")));
        HttpResponse<String> created = editor.post(PAGES, JSON.writeValueAsString(Map.of("slug", "own", "data", page)));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        long id = JSON.readTree(created.body()).get("id").asLong();
        act(editor, id, "publish");

        save(editor, id, Map.of("title", "Own", "template", page.get("template"),
                "blocks", List.of(text("one", "First words"), text("two", "More words"))));
        act(editor, id, "publish");

        assertThat(ids(item(editor, id).get("data").get("blocks"))).containsExactly("one", "two");
        assertThat(site.getBean(JdbcTemplate.class)
                .queryForObject("select blocks from " + table + " where id = ?", String.class, id))
                .contains("First words", "More words");
        assertThat(ids(publicBlocks(site, "own"))).containsExactly("one", "two");
        assertThat(drawn(site, "/own")).containsSubsequence("<p>First words</p>", "<p>More words</p>");
    }

    // ---- making templates and pages -----------------------------------------------------------------------------

    private static long twoSlots(ApplicationContext site) {
        return PageApps.createTemplate(site, Map.of("name", "Two Slots", "file", "pages/two-slots",
                "slots", List.of(Map.of("key", "content"), Map.of("key", "sidebar"))));
    }

    private static Map<String, Object> text(String id, String words) {
        return Map.of("_type", "rich-text", "_id", id, "slot", "content", "text", "<p>" + words + "</p>");
    }

    private static Map<String, Object> form(String title, Object... blocks) {
        return Map.of("title", title, "template", template, "blocks", List.of(blocks));
    }

    /** Published, with its slug as its title. */
    private static long published(String slug, Object... blocks) {
        long id = PageApps.createPage(app, slug, form(slug, blocks));
        PageApps.publish(app, id);
        return id;
    }

    private static long upload(ApplicationContext site) throws IOException {
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", png);
        return site.getBean(MediaService.class)
                .upload(new MockMultipartFile("file", "dot.png", "image/png", png.toByteArray()), "A dot").getId();
    }

    // ---- the admin API ------------------------------------------------------------------------------------------

    /** The editor's Save: the whole form. On a published page it becomes the pending revision. */
    private static void save(AdminSession editor, long id, Map<String, Object> form)
            throws IOException, InterruptedException {
        HttpResponse<String> response = editor.put(PAGES + "/" + id, JSON.writeValueAsString(Map.of("data", form)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    /** The editor's Publish or Discard button. */
    private static void act(AdminSession editor, long id, String action) throws IOException, InterruptedException {
        HttpResponse<String> response = editor.post(PAGES + "/" + id + "/" + action, "");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private static JsonNode item(AdminSession editor, long id) throws IOException, InterruptedException {
        return JSON.readTree(editor.get(PAGES + "/" + id).body());
    }

    // ---- what visitors get --------------------------------------------------------------------------------------

    private static JsonNode publicBlocks(ApplicationContext site, String slug)
            throws IOException, InterruptedException {
        return JSON.readTree(get(site, "/cms/api/content/page/" + slug).body()).get("data").get("blocks");
    }

    private static List<String> ids(JsonNode blocks) {
        return blocks.valueStream().map(b -> b.get("_id").asString()).toList();
    }

    private static String drawn(ApplicationContext site, String path) throws IOException, InterruptedException {
        HttpResponse<String> response = get(site, path);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response.body();
    }

    private static HttpResponse<String> get(ApplicationContext site, String path)
            throws IOException, InterruptedException {
        return CLIENT.send(HttpRequest.newBuilder(URI.create(PageApps.baseUrl(site) + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
