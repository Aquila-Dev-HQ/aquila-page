package dev.aquilacms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.kept.KeptPagesApp;
import dev.aquilacms.cms.items.ItemService;
import dev.aquilacms.cms.types.CmsTypeRegistry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The PostgreSQL migration against a real server. Skipped when Docker isn't available. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = KeptPagesApp.class)
class PagePostgresIT {

    @Container static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    // Overrides the test application.yml datasource with the container's, before the Spring context starts.
    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired ApplicationContext app;
    @Autowired ItemService items;
    @Autowired CmsTypeRegistry types;
    @Autowired JdbcTemplate jdbc;

    /** What ddl-auto=validate, which the site starts with, does not look at. PostgreSQL keeps the names in lower case. */
    @Test
    void migrationMakesTheForeignKeyAndAMillionCharacterColumn() {
        assertThat(jdbc.queryForList("select script from aquila_page_flyway_history where type = 'SQL'",
                String.class)).containsExactly("V1__pages.sql");
        assertThat(jdbc.queryForObject("select character_maximum_length from information_schema.columns"
                + " where table_name = 'aquila_page' and column_name = 'blocks'", Integer.class)).isEqualTo(1_000_000);
        assertThat(jdbc.queryForList("select constraint_type from information_schema.table_constraints"
                + " where table_name = 'aquila_page' and constraint_type = 'FOREIGN KEY'", String.class)).hasSize(1);
    }

    @Test
    void migrationAndEntityAgreeOnPostgres() {
        long template = PageApps.createTemplate(app, Map.of("name", "Content Page", "file", "pages/content",
                "slots", List.of(Map.of("key", "content", "blocks", List.of(Map.of("block", "rich-text"))))));
        // Longer than varchar(255), to show the blocks column really is long.
        String text = "<p>" + "b".repeat(400) + "</p>";
        long id = PageApps.createPage(app, "postgres",
                Map.of("title", "On PostgreSQL", "template", template, "homePage", true,
                        "blocks", List.of(Map.of("_type", "rich-text", "slot", "content", "text", text))));
        PageApps.publish(app, id);

        AbstractPage page = (AbstractPage) items.load(types.get("page"), id).entity();
        assertThat(page).extracting("title", "homePage").containsExactly("On PostgreSQL", true);
        assertThat(page.getTemplate().getId()).isEqualTo(template);
        assertThat(page.getBlocks()).singleElement().extracting("slot", "text").containsExactly("content", text);
    }
}
