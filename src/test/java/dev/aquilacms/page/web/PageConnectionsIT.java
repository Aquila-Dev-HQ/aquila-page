package dev.aquilacms.page.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.counted.CountedConnections;
import com.example.pageapp.counted.CountedConnectionsApp;
import dev.aquilacms.page.PageApps;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ConfigurableApplicationContext;

/** Which requests need the database: those for a page, and not the ones that merely come past the page mappings. */
class PageConnectionsIT {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private static ConfigurableApplicationContext app;
    private static CountedConnections database;

    @BeforeAll
    static void start() {
        app = PageApps.start(CountedConnectionsApp.class);
        database = app.getBean(CountedConnections.class);
        PageApps.publish(app, PageApps.createPage(app, "about",
                Map.of("title", "About", "template", PageApps.contentTemplate(app))));
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @BeforeEach
    void forgetEarlierConnections() {
        database.takenSinceLastAsked();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/notes.txt", "/css/site.css", "/cms/admin/", "/cms/admin/plugins/page/plugin.js"})
    void filesAreServedWithoutTheDatabase(String path) throws Exception {
        assertThat(send("GET", path)).isEqualTo(200);
        assertThat(send("HEAD", path)).isEqualTo(200);
        assertThat(database.takenSinceLastAsked()).isZero();

        database.setDown(true);
        try {
            assertThat(send("GET", path)).isEqualTo(200);
        } finally {
            database.setDown(false);
        }
    }

    @Test
    void aPathOfSeveralSegmentsNeedsNoDatabase() throws Exception {
        assertThat(send("GET", "/about/team")).isEqualTo(404);
        assertThat(database.takenSinceLastAsked()).isZero();
    }

    /** Also shows that the counter counts. */
    @Test
    void aPageDoesNeedIt() throws Exception {
        assertThat(send("GET", "/about")).isEqualTo(200);
        assertThat(database.takenSinceLastAsked()).isPositive();
    }

    @Test
    void theHomePageIsLookedUpOnce() throws Exception {
        assertThat(send("GET", "/")).isEqualTo(404);
        assertThat(database.takenSinceLastAsked()).isEqualTo(1);
    }

    private static int send(String method, String path) throws IOException, InterruptedException {
        return CLIENT.send(HttpRequest.newBuilder(URI.create(PageApps.baseUrl(app) + path))
                .method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }
}
