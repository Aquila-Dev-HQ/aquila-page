package dev.aquilacms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.extended.ExtendedPagesApp;
import com.example.pageapp.replaced.ReplacedPagesApp;
import com.example.pageapp.replaced.SitePage;
import dev.aquilacms.cms.types.CmsFieldDescriptor;
import dev.aquilacms.cms.types.CmsTypeDescriptor;
import dev.aquilacms.cms.types.CmsTypeRegistry;
import dev.aquilacms.core.EntityRegistry;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A site with its own page class, and a site that adds a field to the module's page: pages still work in both. Each
 * site is shared by its tests and emptied before each.
 */
class ReplaceAndExtendIT {

    // Doesn't follow redirects (the JDK's default), so a test sees the 302 itself.
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private static ConfigurableApplicationContext replaced;
    private static ConfigurableApplicationContext extended;
    private static long heroTemplate;
    private static long plainTemplate;

    @BeforeAll
    static void start() {
        replaced = PageApps.start(ReplacedPagesApp.class, "spring.flyway.enabled=true");
        extended = PageApps.start(ExtendedPagesApp.class, "spring.flyway.enabled=true");
        // Its view shows the field only SitePage has.
        heroTemplate = PageApps.createTemplate(replaced, "Hero Page", "pages/hero");
        plainTemplate = PageApps.createTemplate(extended, "Plain Page", "pages/content");
    }

    @AfterAll
    static void stop() {
        replaced.close();
        extended.close();
    }

    @BeforeEach
    void noPages() {
        jdbc(replaced).update("delete from cms_revision");
        jdbc(replaced).update("delete from site_page");
        jdbc(extended).update("delete from cms_revision");
        jdbc(extended).update("delete from page_seo");
        jdbc(extended).update("delete from aquila_page");
    }

    @Test
    void replacedPageKeepsTheApiIdAndIsServed() throws Exception {
        EntityRegistry entities = replaced.getBean(EntityRegistry.class);
        assertThat(entities.activeClass(AbstractPage.class)).isEqualTo(SitePage.class);
        assertThat(entities.entityClasses()).doesNotContain(DefaultPage.class);
        CmsTypeDescriptor page = replaced.getBean(CmsTypeRegistry.class).get("page");
        assertThat(page.entityClass()).isEqualTo(SitePage.class);
        assertThat(page.fields()).extracting(CmsFieldDescriptor::name)
                .containsExactlyInAnyOrder("title", "template", "blocks", "homePage", "heroColour");

        published(replaced, "green", Map.of("title", "Green", "template", heroTemplate, "heroColour", "sea green"));

        HttpResponse<String> response = get(replaced, "/green");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("<h1>Green</h1>", "hero colour: <span>sea green</span>");
    }

    @Test
    void defaultTableStaysEmptyWhenReplaced() {
        published(replaced, "a", Map.of("title", "Page A", "template", heroTemplate));

        // The module's migration still ran, so its table is there to be counted.
        assertThat(count(replaced, "aquila_page")).isZero();
        assertThat(count(replaced, "site_page")).isEqualTo(1);
    }

    /** The site's table has no foreign key to the templates (see V1__site_tables.sql); the CMS itself refuses. */
    @Test
    void templateOfAReplacedPageCannotBeDeleted() throws Exception {
        long template = PageApps.createTemplate(replaced, "Used Page", "pages/hero");
        published(replaced, "a", Map.of("title", "Page A", "template", template));

        HttpResponse<String> refused = AdminSession.login(PageApps.baseUrl(replaced))
                .delete("/cms/api/admin/types/page-template/items/" + template);

        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(409);
        assertThat(refused.body()).contains("Can't delete Used Page: 1 page refers to it.");
    }

    @Test
    void homeTickMovesBetweenReplacedPages() throws Exception {
        long a = published(replaced, "a", heroForm("Page A"));

        published(replaced, "b", heroForm("Page B")); // a draft that goes live

        assertThat(get(replaced, "/").body()).contains("<h1>Page B</h1>");
        assertThat(ticked(a)).isFalse();
        assertThat(get(replaced, "/a").statusCode()).isEqualTo(200);
        assertThat(get(replaced, "/b").statusCode()).isEqualTo(302);

        PageApps.update(replaced, a, heroForm("Page A"));
        PageApps.publish(replaced, a); // a pending edit that goes live, on a page first published before B

        assertThat(get(replaced, "/").body()).contains("<h1>Page A</h1>");
        assertThat(get(replaced, "/b").statusCode()).isEqualTo(200);
    }

    @Test
    void extensionFieldIsEditedWithThePage() throws Exception {
        long id = PageApps.createPage(extended, "seo",
                Map.of("title", "Found", "template", plainTemplate, "metaDescription", "x"));

        assertThat(data(extended, id).get("metaDescription").asString()).isEqualTo("x");
        assertThat(jdbc(extended).queryForObject("select meta_description from page_seo where id = ?", String.class, id))
                .isEqualTo("x");

        PageApps.update(extended, id, Map.of("title", "Found", "template", plainTemplate, "metaDescription", "y"));

        assertThat(data(extended, id).get("metaDescription").asString()).isEqualTo("y");
        assertThat(jdbc(extended).queryForObject("select meta_description from page_seo where id = ?", String.class, id))
                .isEqualTo("y");
    }

    @Test
    void extendedAppServesPages() throws Exception {
        published(extended, "about",
                Map.of("title", "About", "template", plainTemplate, "metaDescription", "x", "homePage", false));
        published(extended, "welcome", Map.of("title", "Welcome", "template", plainTemplate, "homePage", true));

        HttpResponse<String> about = get(extended, "/about");
        assertThat(about.statusCode()).isEqualTo(200);
        assertThat(about.body()).contains("<h1>About</h1>");
        assertThat(get(extended, "/").body()).contains("<h1>Welcome</h1>");
    }

    private static Map<String, Object> heroForm(String title) {
        return Map.of("title", title, "template", heroTemplate, "homePage", true);
    }

    private static long published(ApplicationContext site, String slug, Map<String, Object> form) {
        long id = PageApps.createPage(site, slug, form);
        PageApps.publish(site, id);
        return id;
    }

    /** The item's form as the admin's edit screen gets it: the page's fields and its extensions', in one object. */
    private static JsonNode data(ApplicationContext site, long id) throws IOException, InterruptedException {
        String item = AdminSession.login(PageApps.baseUrl(site)).get("/cms/api/admin/types/page/items/" + id).body();
        return JsonMapper.builder().build().readTree(item).get("data");
    }

    private static boolean ticked(long id) {
        return jdbc(replaced).queryForObject("select home_page from site_page where id = ?", Boolean.class, id);
    }

    private static int count(ApplicationContext site, String table) {
        return jdbc(site).queryForObject("select count(*) from " + table, Integer.class);
    }

    private static JdbcTemplate jdbc(ApplicationContext site) {
        return site.getBean(JdbcTemplate.class);
    }

    private static HttpResponse<String> get(ApplicationContext site, String path)
            throws IOException, InterruptedException {
        return CLIENT.send(HttpRequest.newBuilder(URI.create(PageApps.baseUrl(site) + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
