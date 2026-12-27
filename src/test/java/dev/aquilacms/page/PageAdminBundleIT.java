package dev.aquilacms.page;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.kept.KeptPagesApp;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The module's own part of the admin: the script and stylesheet that Vite builds into the jar from {@code admin/}, and
 * the admin app's config response, which tells it to load them. All are public; the data they ask for needs a login.
 */
class PageAdminBundleIT {

    private static final String SCRIPT = "/cms/admin/plugins/page/plugin.js";
    private static final String STYLESHEET = "/cms/admin/plugins/page/plugin.css";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static ConfigurableApplicationContext app;

    @BeforeAll
    static void start() {
        app = PageApps.start(KeptPagesApp.class);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @Test
    void configListsThePageBundle() throws Exception {
        assertThat(plugins(app).valueStream().map(JsonNode::asString)).contains(STYLESHEET, SCRIPT);
    }

    @Test
    void bundleIsServedAndHasNoVueInside() throws Exception {
        HttpResponse<String> response = get(app, SCRIPT);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("slots.blocks", "/page/template-files", "/types/page-template/items/");
        // With Vue inside, the file would be many times this size and hold Vue's createApp.
        assertThat(response.body().length()).isLessThan(40_000);
        assertThat(response.body()).doesNotContain("createApp");
    }

    @Test
    void stylesheetIsServed() throws Exception {
        assertThat(get(app, STYLESHEET).statusCode()).isEqualTo(200);
    }

    @Test
    void switchedOffModuleOffersNoBundle() throws Exception {
        try (var off = PageApps.start(KeptPagesApp.class, "aquila.page.enabled=false")) {
            assertThat(plugins(off)).isEmpty();
        }
    }

    private static JsonNode plugins(ConfigurableApplicationContext site) throws Exception {
        HttpResponse<String> response = get(site, "/cms/api/admin/config");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body()).get("plugins");
    }

    private static HttpResponse<String> get(ConfigurableApplicationContext site, String path) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create(PageApps.baseUrl(site) + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
