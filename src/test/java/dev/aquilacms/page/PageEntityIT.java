package dev.aquilacms.page;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.pageapp.blocks.BlocksApp;
import com.example.pageapp.kept.KeptPagesApp;
import dev.aquilacms.cms.content.CmsFieldType;
import dev.aquilacms.cms.service.CmsValidationException;
import dev.aquilacms.cms.types.CmsFieldDescriptor;
import dev.aquilacms.cms.types.CmsTypeDescriptor;
import dev.aquilacms.cms.types.CmsTypeRegistry;
import dev.aquilacms.core.EntityRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The module's page entity and table, in a site that keeps them. Tests share one site, so each uses its own slug. */
class PageEntityIT {

    private static ConfigurableApplicationContext app;

    @BeforeAll
    static void start() {
        app = PageApps.start(KeptPagesApp.class);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    private static List<String> tables(ConfigurableApplicationContext ctx) {
        return ctx.getBean(JdbcTemplate.class).queryForList(
                "select TABLE_NAME from INFORMATION_SCHEMA.TABLES where TABLE_SCHEMA = 'PUBLIC'", String.class);
    }

    private static Map<String, Object> row(long id) {
        return app.getBean(JdbcTemplate.class).queryForMap("select * from aquila_page where id = ?", id);
    }

    private static Map<String, Object> form(String title) {
        return Map.of("title", title, "template", PageApps.contentTemplate(app));
    }

    @Test
    void pageTableExistsAndValidates() {
        // The site started with ddl-auto=validate, so Hibernate has already found the table and the columns right.
        assertThat(tables(app)).contains("AQUILA_PAGE", "AQUILA_PAGE_TEMPLATE", "AQUILA_PAGE_FLYWAY_HISTORY");
        JdbcTemplate jdbc = app.getBean(JdbcTemplate.class);
        assertThat(jdbc.queryForList("select \"script\" from AQUILA_PAGE_FLYWAY_HISTORY where \"type\" = 'SQL'",
                String.class)).containsExactly("V1__pages.sql");
        // validate doesn't look at constraints, so ask the database for this one.
        assertThat(jdbc.queryForList("select CONSTRAINT_NAME from INFORMATION_SCHEMA.TABLE_CONSTRAINTS"
                + " where TABLE_NAME = 'AQUILA_PAGE' and CONSTRAINT_TYPE = 'UNIQUE'", String.class))
                .containsExactly("UQ_AQUILA_PAGE_SLUG");
    }

    @Test
    void pagesAreACmsType() {
        CmsTypeDescriptor page = app.getBean(CmsTypeRegistry.class).get("page");

        assertThat(page.entityClass()).isEqualTo(DefaultPage.class);
        assertThat(page.nameFallback()).isEqualTo("Page");
        assertThat(page.pluralFallback()).isEqualTo("Pages");
        assertThat(page.fields()).extracting(CmsFieldDescriptor::name)
                .containsExactly("title", "template", "blocks", "homePage");
        CmsFieldDescriptor template = page.field("template").orElseThrow();
        assertThat(template.type()).isEqualTo(CmsFieldType.LINK);
        assertThat(template.required()).isTrue();
        assertThat(template.listed()).isTrue();
    }

    @Test
    void aPageNeedsAnExistingTemplate() {
        assertThatThrownBy(() -> PageApps.createPage(app, "without", Map.of("title", "Without")))
                .isInstanceOf(CmsValidationException.class)
                .hasMessageContaining("template=must not be null");
        assertThatThrownBy(() -> PageApps.createPage(app, "without", Map.of("title", "Without", "template", 9999)))
                .isInstanceOf(CmsValidationException.class)
                .hasMessageContaining("template=page-template #9999 not found");
    }

    @Test
    void bodyIsNoLongerAField() {
        assertThatThrownBy(() -> PageApps.createPage(app, "body", Map.of("title", "Body",
                "template", PageApps.contentTemplate(app), "body", "<p>Hello</p>")))
                .isInstanceOf(CmsValidationException.class)
                .hasMessageContaining("body=unknown field");
    }

    @Test
    void blocksAreAMixedListOfEveryBlockTypeOfTheSite() {
        try (var site = PageApps.start(BlocksApp.class)) {
            CmsFieldDescriptor blocks = site.getBean(CmsTypeRegistry.class).get("page").field("blocks").orElseThrow();

            assertThat(blocks.type()).isEqualTo(CmsFieldType.REPEATER);
            assertThat(blocks.mixed()).isTrue();
            assertThat(blocks.maxLength()).isEqualTo(1_000_000);
            assertThat(blocks.records()).containsExactly("button", "hero", "image-gallery", "latest", "rich-text");

            long id = PageApps.createPage(site, "mixed", Map.of("title", "Mixed",
                    "template", PageApps.contentTemplate(site),
                    "blocks", List.of(
                            Map.of("_type", "hero", "slot", "content", "source", "row1", "heading", "Hello"),
                            Map.of("_type", "rich-text", "slot", "sidebar", "text", "<p>Text</p>"))));

            String stored = site.getBean(JdbcTemplate.class)
                    .queryForObject("select blocks from aquila_page where id = ?", String.class, id);
            JsonNode records = JsonMapper.builder().build().readTree(stored);
            assertThat(records.valueStream().map(r -> r.get("_type").asString())).containsExactly("hero", "rich-text");
            assertThat(records.valueStream().map(r -> r.get("slot").asString())).containsExactly("content", "sidebar");
            assertThat(records.get(0).get("source").asString()).isEqualTo("row1");
        }
    }

    /** What the CMS lets through, the database must hold: a list only just within the limit is stored whole. */
    @Test
    void theBlocksColumnHoldsAMillionCharacters() {
        List<Object> blocks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            blocks.add(Map.of("_type", "rich-text", "text", "x".repeat(199_000)));
        }
        Map<String, Object> form = new HashMap<>(form("Long"));
        form.put("blocks", blocks);

        long id = PageApps.createPage(app, "just-fits", form);

        assertThat(app.getBean(JdbcTemplate.class).queryForObject(
                "select length(blocks) from aquila_page where id = ?", Integer.class, id))
                .isBetween(995_000, 1_000_000);

        blocks.add(Map.of("_type", "rich-text", "text", "x".repeat(10_000)));
        assertThatThrownBy(() -> PageApps.createPage(app, "too-long", form))
                .isInstanceOf(CmsValidationException.class)
                .hasMessageContaining("of at most 1000000 characters");
    }

    @Test
    void activeClassIsTheDefault() {
        assertThat(app.getBean(EntityRegistry.class).activeClass(AbstractPage.class)).isEqualTo(DefaultPage.class);
    }

    @Test
    void aPageCanBeCreatedPublishedAndTrashed() {
        // No slug given: the CMS makes one from the title.
        long id = PageApps.createPage(app, null, form("About"));
        long second = PageApps.createPage(app, null, form("About"));

        assertThat(row(id)).containsEntry("SLUG", "about").containsEntry("STATUS", "DRAFT")
                .containsEntry("HOME_PAGE", false);
        assertThat(row(second)).containsEntry("SLUG", "about-2");
        // A slug that was asked for is never changed behind the editor's back: a taken one is refused.
        assertThatThrownBy(() -> PageApps.createPage(app, "about", form("Another")))
                .isInstanceOf(CmsValidationException.class)
                .hasMessageContaining("slug=already in use");

        PageApps.publish(app, id);
        assertThat(row(id)).containsEntry("STATUS", "PUBLISHED").doesNotContainEntry("PUBLISHED_AT", null);

        PageApps.update(app, id, form("About us"));
        assertThat(row(id)).containsEntry("TITLE", "About");
        PageApps.publish(app, id);
        assertThat(row(id)).containsEntry("TITLE", "About us");

        PageApps.unpublish(app, id);
        assertThat(row(id)).containsEntry("STATUS", "DRAFT");

        PageApps.trash(app, id);
        assertThat(row(id)).doesNotContainEntry("DELETED_AT", null);
    }

    @Test
    void switchedOffModuleAddsNothing() {
        try (var off = PageApps.start(KeptPagesApp.class, "aquila.page.enabled=false")) {
            assertThat(off.getBean(CmsTypeRegistry.class).find("page")).isEmpty();
            assertThat(off.getBean(EntityRegistry.class).entityClasses()).doesNotContain(DefaultPage.class);
            // The CMS is still on, so its tables are there; none of this module's are.
            assertThat(tables(off)).contains("CMS_REVISION").noneMatch(table -> table.startsWith("AQUILA_PAGE"));
        }
    }

    @Test
    void cmsSwitchedOffSwitchesPagesOffToo() {
        // The module is pages for the CMS: without the CMS there is nothing to edit them with, so it stays out too.
        try (var off = PageApps.start(KeptPagesApp.class, "aquila.cms.enabled=false")) {
            assertThat(off.getBean(EntityRegistry.class).entityClasses()).doesNotContain(DefaultPage.class);
            assertThat(tables(off)).noneMatch(table -> table.startsWith("AQUILA_PAGE"));
        }
    }
}
