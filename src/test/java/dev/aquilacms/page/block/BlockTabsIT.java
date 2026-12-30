package dev.aquilacms.page.block;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.pageapp.broken.blanktab.BlankTabApp;
import com.example.pageapp.broken.blanktab.BlankTabBlock;
import com.example.pageapp.mailing.MailingApp;
import com.example.pageapp.tabs.TabsApp;
import dev.aquilacms.core.AquilaStartupException;
import dev.aquilacms.page.AdminSession;
import dev.aquilacms.page.PageApps;
import dev.aquilacms.page.block.BlockTabs.Tab;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.json.JsonMapper;

/** The tabs of a running site's blocks: how they are worked out, and what the admin is told about them. */
class BlockTabsIT {

    private static final String URL = "/cms/api/admin/page/block-tabs";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static ConfigurableApplicationContext app;

    @BeforeAll
    static void start() {
        app = PageApps.start(TabsApp.class, "spring.messages.basename=com/example/pageapp/tabs/messages");
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    private static List<Tab> tabsOf(String block) {
        return app.getBean(BlockTabs.class).all().get(block);
    }

    private static Tab tab(String block, String name) {
        return tabsOf(block).stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void unmarkedFieldsAreOnContentWhichComesFirst() {
        assertThat(tabsOf("styled")).extracting(Tab::name).containsExactly("Content", "Style", "Advanced");
    }

    @Test
    void spellingsOfOneNameAreOneTab() {
        assertThat(tab("styled", "Style").keys()).containsExactly("variant", "level", "tone");
    }

    @Test
    void contentCanBeNamed() {
        assertThat(tab("styled", "Content").keys()).containsExactly("heading", "note");
    }

    @Test
    void slotAndSourceAreOnNoTab() {
        assertThat(app.getBean(BlockTabs.class).all().values())
                .isNotEmpty()
                .allSatisfy(tabs -> assertThat(tabs).flatExtracting(Tab::keys).doesNotContain("slot", "source"));
    }

    @Test
    void anInheritedFieldKeepsItsTab() {
        assertThat(tabsOf("inheriting")).containsExactly(
                new Tab("Content", "Content", List.of("heading")),
                new Tab("Style", "Style", List.of("spacing")));
    }

    @Test
    void aBlockWithOneTabIsLeftOut() {
        assertThat(app.getBean(BlockTabs.class).all()).doesNotContainKeys("plain", "one-tab");
    }

    @Test
    void aLabelComesFromTheMessagesFile() {
        assertThat(tab("styled", "Advanced").label()).isEqualTo("Expert");
        assertThat(tab("styled", "Style").label()).isEqualTo("Style");
    }

    @Test
    void theEndpointGivesTheSameToALoggedInAdmin() throws Exception {
        HttpResponse<String> response = AdminSession.login(PageApps.baseUrl(app)).get(URL);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(JSON.readTree(response.body()))
                .isEqualTo(JSON.valueToTree(app.getBean(BlockTabs.class).all()));
    }

    @Test
    void theEndpointNeedsASession() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(PageApps.baseUrl(app) + URL)).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void aBlankNameStopsTheStart() {
        assertThatThrownBy(() -> PageApps.start(BlankTabApp.class))
                .isInstanceOf(AquilaStartupException.class)
                .hasMessageContaining(BlankTabBlock.class.getName())
                .hasMessageContaining("heading");
    }

    @Test
    void aSiteWithASecondMessageSourceStartsAndIsAskedForItsOrdinaryLabels() {
        try (var site = PageApps.start(MailingApp.class,
                "spring.messages.basename=com/example/pageapp/mailing/messages")) {
            assertThat(site.getBean(BlockTabs.class).all().get("sign-up"))
                    .extracting(Tab::label).containsExactly("Content", "How it is sent");
        }
    }

    // The tabs are read while the site starts, so this needs Spring Boot to create the bean that reads them even then.
    @Test
    void aSiteThatCreatesItsBeansLazilyHasTheTabsToo() throws Exception {
        try (var site = PageApps.start(TabsApp.class, "spring.main.lazy-initialization=true")) {
            HttpResponse<String> response = AdminSession.login(PageApps.baseUrl(site)).get(URL);

            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(JSON.readTree(response.body()).propertyNames()).contains("styled", "inheriting");
        }
    }
}
