package dev.aquilacms.page.template;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.blocks.BlocksApp;
import dev.aquilacms.page.AdminSession;
import dev.aquilacms.page.PageApps;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Making a template in the CMS, over its admin API: the slots and rows it holds, and what is refused. */
class PageTemplateIT {

    private static final String ITEMS = "/cms/api/admin/types/page-template/items";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static ConfigurableApplicationContext app;
    private static AdminSession admin;

    @BeforeAll
    static void start() throws Exception {
        app = PageApps.start(BlocksApp.class);
        admin = AdminSession.login(PageApps.baseUrl(app));
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @Test
    void templateWithSlotsAndRowsIsStoredAndReadBack() throws Exception {
        JsonNode created = json(create("""
                {"name": "Content Page", "file": "pages/two-slots", "controller": "footer-data", "slots": [
                  {"key": "content", "label": "Main content", "blocks": [
                    {"block": "hero", "name": "Large banner", "cssClass": "banner-lg wide_1"},
                    {"block": "hero", "name": "Small banner", "cssClass": "banner-sm"},
                    {"block": "rich-text"}]},
                  {"key": "sidebar"}]}"""), 201);

        JsonNode data = json(admin.get(ITEMS + "/" + created.get("id").asLong()), 200).get("data");
        assertThat(data.get("name").asString()).isEqualTo("Content Page");
        assertThat(data.get("file").asString()).isEqualTo("pages/two-slots");
        assertThat(data.get("controller").asString()).isEqualTo("footer-data");
        JsonNode slots = data.get("slots");
        assertThat(texts(slots, "key")).containsExactly("content", "sidebar");
        assertThat(slots.get(0).get("label").asString()).isEqualTo("Main content");
        JsonNode rows = slots.get(0).get("blocks");
        assertThat(texts(rows, "block")).containsExactly("hero", "hero", "rich-text");
        assertThat(texts(rows, "cssClass").subList(0, 2)).containsExactly("banner-lg wide_1", "banner-sm");
        assertThat(rows.get(1).get("name").asString()).isEqualTo("Small banner");
        assertThat(slots.get(1).get("blocks")).isEmpty();
        // The ids by which a placed block remembers its row.
        assertThat(texts(slots, "_id")).doesNotHaveDuplicates().allMatch(id -> !id.isBlank());
        assertThat(texts(rows, "_id")).doesNotHaveDuplicates().allMatch(id -> !id.isBlank());
    }

    @Test
    void twoSlotsWithOneKeyAreRefused() throws Exception {
        assertThat(errors("""
                {"name": "Twice", "file": "pages/content", "slots": [{"key": "content"}, {"key": "content"}]}"""))
                .isEqualTo(JSON.readTree("{\"slots\": \"two slots have the same key; give each its own\"}"));
    }

    @Test
    void mistakesInsideASlotAreReportedAtTheirPlace() throws Exception {
        assertThat(errors("""
                {"name": "Bad", "file": "pages/content", "slots": [
                  {"key": "Main Content"},
                  {"key": "sidebar", "blocks": [
                    {"block": "rich-text", "cssClass": "a\\"b"},
                    {"block": "no-such-block"},
                    {"name": "No block chosen"}]},
                  {"label": "No key"}]}""")).isEqualTo(JSON.readTree("""
                {"slots[0].key": "may only hold lower-case letters, digits and hyphens",
                 "slots[1].blocks[0].cssClass": "may only hold letters, digits, hyphens, underscores and spaces",
                 "slots[1].blocks[1].block": "must be one of: button, hero, image-gallery, latest, rich-text",
                 "slots[1].blocks[2].block": "must not be blank",
                 "slots[2].key": "must not be blank"}"""));
    }

    @Test
    void nameAndFileAreRequiredAndTheSelectsAreChecked() throws Exception {
        JsonNode missing = errors("{}");
        assertThat(missing.propertyNames()).containsExactlyInAnyOrder("name", "file");

        JsonNode unknown = errors("""
                {"name": "Odd", "file": "blocks/hero", "controller": "gone-data"}""");
        assertThat(unknown.get("file").asString()).startsWith("must be one of: ").contains("pages/two-slots");
        assertThat(unknown.get("controller").asString()).isEqualTo("must be one of: footer-data, blog-sidebar-data");
    }

    @Test
    void theFormOffersTheSitesFilesControllersAndBlocks() throws Exception {
        JsonNode type = json(admin.get("/cms/api/admin/types/page-template"), 200);

        assertThat(type.get("name").asString()).isEqualTo("Template");
        assertThat(type.get("plural").asString()).isEqualTo("Templates");
        assertThat(type.get("publishable").asBoolean()).isFalse();
        assertThat(type.get("softDeletable").asBoolean()).isFalse();
        assertThat(texts(type.get("fields"), "key")).containsExactly("name", "file", "controller", "slots");
        assertThat(app.getBean(BlockTypeOptions.class).options()).containsExactly(
                Map.entry("button", "Button"),
                Map.entry("hero", "Hero"),
                Map.entry("image-gallery", "Image gallery"),
                Map.entry("latest", "Latest"),
                Map.entry("rich-text", "Rich text"));
    }

    @Test
    void templatesAreNotInThePublicApi() throws Exception {
        assertThat(admin.get("/cms/api/content/page-template").statusCode()).isEqualTo(404);
    }

    @Test
    void aTemplateInUseCannotBeDeleted() throws Exception {
        long template = PageApps.createTemplate(app, "Used Page", "pages/content");
        long page = PageApps.createPage(app, "user", Map.of("title", "User", "template", template));

        assertThat(json(admin.delete(ITEMS + "/" + template), 409).get("detail").asString())
                .isEqualTo("Can't delete Used Page: 1 page refers to it.");

        // A page in the trash can come back, so it still counts.
        PageApps.trash(app, page);
        assertThat(admin.delete(ITEMS + "/" + template).statusCode()).isEqualTo(409);

        assertThat(admin.delete("/cms/api/admin/types/page/items/" + page + "?permanent=true").statusCode())
                .isEqualTo(204);
        assertThat(admin.delete(ITEMS + "/" + template).statusCode()).isEqualTo(204);
        assertThat(admin.get(ITEMS + "/" + template).statusCode()).isEqualTo(404);
    }

    private static HttpResponse<String> create(String data) throws Exception {
        return admin.post(ITEMS, "{\"data\": " + data + "}");
    }

    private static JsonNode errors(String data) throws Exception {
        return json(create(data), 400).get("errors");
    }

    private static List<String> texts(JsonNode list, String key) {
        return list.valueStream().map(entry -> entry.get(key).asString("")).toList();
    }

    private static JsonNode json(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        return JSON.readTree(response.body());
    }
}
