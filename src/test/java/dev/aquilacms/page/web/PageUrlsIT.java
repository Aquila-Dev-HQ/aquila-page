package dev.aquilacms.page.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.pageapp.kept.KeptPagesApp;
import dev.aquilacms.cms.content.LinkRef;
import dev.aquilacms.cms.controller.dto.LinkView;
import dev.aquilacms.page.PageApps;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;

/** The address of a page that is only known by a link to it; {@link PageUrlsTest} has what needs no database. */
class PageUrlsIT {

    private static ConfigurableApplicationContext app;
    private static PageUrls urls;

    @BeforeAll
    static void start() {
        app = PageApps.start(KeptPagesApp.class);
        urls = app.getBean(PageUrls.class);
    }

    @AfterAll
    static void stop() {
        app.close();
    }

    @Test
    void everyKindOfLinkToAPublishedPageGivesItsAddress() {
        long id = published("about", false);

        assertThat(urls.of(id)).isEqualTo("/about");
        assertThat(urls.of((int) id)).isEqualTo("/about");
        assertThat(urls.of(new LinkRef<>(id))).isEqualTo("/about");
        assertThat(urls.of(new LinkView(id, "About", "about"))).isEqualTo("/about");
        assertThat(urls.of(Map.of("id", id))).isEqualTo("/about");
        assertThat(urls.of(Map.of("id", id, "title", "About", "slug", "about"))).isEqualTo("/about");
    }

    @Test
    void linkToTheHomePageGivesTheRoot() {
        long id = published("welcome", true);

        assertThat(urls.of(id)).isEqualTo("/");
        assertThat(urls.of(new LinkView(id, "Welcome", "welcome"))).isEqualTo("/");
    }

    @Test
    void linkToAPageNobodyMaySeeGivesNull() {
        long draft = page("draft", false);
        assertThat(urls.of(new LinkRef<>(draft))).isNull();

        long unpublished = published("unpublished", false);
        PageApps.unpublish(app, unpublished);
        assertThat(urls.of(unpublished)).isNull();

        long trashed = published("trashed", false);
        PageApps.trash(app, trashed);
        assertThat(urls.of(trashed)).isNull();
    }

    @Test
    void linkToSomethingElseThanAPageGivesNull() {
        assertThat(urls.of(9999)).isNull();

        // Another type's item can have a page's id; its link then has another slug, or none.
        long id = published("same-id", false);
        assertThat(urls.of(new LinkView(id, "A post", "a-post"))).isNull();
        assertThat(urls.of(new LinkView(id, "An author", null))).isNull();
    }

    private static long page(String slug, boolean home) {
        return PageApps.createPage(app, slug,
                Map.of("title", slug, "template", PageApps.contentTemplate(app), "homePage", home));
    }

    private static long published(String slug, boolean home) {
        long id = page(slug, home);
        PageApps.publish(app, id);
        return id;
    }
}
