package dev.aquilacms.page.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import dev.aquilacms.core.EntityRegistry;
import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.DefaultPage;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** How paths and pages map to each other, without a database; {@link PageServingIT} finds real pages. */
class PageUrlsTest {

    private final EntityManager em = mock(EntityManager.class);
    private final PageUrls urls = new PageUrls(em, mock(EntityRegistry.class));

    @Test
    void findTakesOnlyASingleSegment() {
        assertThat(PageUrls.slugIn("/about")).hasValue("about");
        assertThat(PageUrls.slugIn("/about-us-2")).hasValue("about-us-2");
        assertThat(PageUrls.slugIn("/%61bout")).hasValue("about");

        assertThat(PageUrls.slugIn("/")).isEmpty(); // the home page, which has no slug in its path
        // The rest is refused without asking the database.
        for (String path : new String[] {"", "//", "about", "/about/", "/about/team", "//about", "/a%2Fb", "/About",
                "/favicon.ico", "/..", "/" + "a".repeat(101), "/cms", "/%63ms", "/cms/admin"}) {
            assertThat(urls.find(path)).as(path).isEmpty();
        }
        verifyNoInteractions(em);
    }

    @Test
    void ofBuildsTheSlugUrl() {
        DefaultPage page = new DefaultPage();
        page.getPublication().setSlug("about");

        assertThat(urls.of(page)).isEqualTo("/about");
    }

    @Test
    void noLinkHasNoAddress() {
        assertThat(urls.of((Object) null)).isNull();
        assertThat(urls.of((AbstractPage) null)).isNull();
        verifyNoInteractions(em);
    }

    @Test
    void pageGivenAsALinkIsStillAPage() {
        DefaultPage page = new DefaultPage();
        page.getPublication().setSlug("about");

        assertThat(urls.of((Object) page)).isEqualTo("/about");
    }

    @Test
    void somethingThatIsNoLinkIsAMistakeInTheView() {
        assertThatThrownBy(() -> urls.of(List.of(1, 2)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pageUrls.of needs a page, a link to one or its id");
        assertThatThrownBy(() -> urls.of(Map.of("title", "About")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
