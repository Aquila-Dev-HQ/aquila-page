package dev.aquilacms.page.template;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.blocks.BlocksApp;
import dev.aquilacms.page.AdminSession;
import dev.aquilacms.page.PageApps;
import dev.aquilacms.page.template.TemplateFiles.TemplateFile;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The template files of a running site: the dropdown's choices and what the admin is told about them. */
class TemplateFilesIT {

    private static final String URL = "/cms/api/admin/page/template-files";
    private static final JsonMapper JSON = JsonMapper.builder().build();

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
    void theSitesPageFilesAreFoundWithTheirSlots() {
        TemplateFiles files = app.getBean(TemplateFiles.class);

        assertThat(files.find("pages/two-slots"))
                .contains(new TemplateFile("pages/two-slots", List.of("content", "sidebar")));
        assertThat(files.find("pages/nested/inner"))
                .contains(new TemplateFile("pages/nested/inner", List.of("inner-content")));
        assertThat(files.find("pages/no-slots")).contains(new TemplateFile("pages/no-slots", List.of()));
    }

    @Test
    void blockViewsAreNotTemplateFiles() {
        TemplateFiles files = app.getBean(TemplateFiles.class);

        assertThat(files.all()).extracting(TemplateFile::view).allMatch(view -> view.startsWith("pages/"));
        assertThat(files.find("blocks/hero")).isEmpty();
    }

    @Test
    void optionsAreTheViewNamesInOrder() {
        var options = app.getBean(TemplateFileOptions.class).options();

        assertThat(List.copyOf(options.keySet()))
                .contains("pages/two-slots", "pages/nested/inner", "pages/no-slots")
                .isSorted();
        assertThat(options).allSatisfy((value, label) -> assertThat(label).isEqualTo(value));
    }

    @Test
    void endpointListsTheFilesToAnAdmin() throws Exception {
        HttpResponse<String> response = AdminSession.login(PageApps.baseUrl(app)).get(URL);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.valueStream().toList()).contains(
                JSON.readTree("{\"view\":\"pages/two-slots\",\"slots\":[\"content\",\"sidebar\"]}"),
                JSON.readTree("{\"view\":\"pages/no-slots\",\"slots\":[]}"));
    }

    @Test
    void endpointNeedsALogin() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(PageApps.baseUrl(app) + URL)).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
    }
}
