package dev.aquilacms.page.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import com.example.pageapp.blocks.BlocksApp;
import com.example.pageapp.blocks.BlogSidebarData;
import com.example.pageapp.blocks.FooterData;
import com.example.pageapp.broken.samecontroller.SameControllerApp;
import dev.aquilacms.core.AquilaStartupException;
import dev.aquilacms.page.PageApps;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ConfigurableApplicationContext;

/** The page controllers a running site has, and what stops a start. */
class PageControllersIT {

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
    void controllerIsFoundByItsClassName() {
        PageControllers controllers = app.getBean(PageControllers.class);

        assertThat(controllers.find("footer-data")).containsSame(app.getBean(FooterData.class));
        assertThat(controllers.find("blog-sidebar-data")).containsSame(app.getBean(BlogSidebarData.class));
    }

    @Test
    void proxiedControllerKeepsTheNamesOfTheSitesClass() {
        FooterData proxy = app.getBean(FooterData.class);
        // The premise: what Spring handed out is a generated subclass.
        assertThat(AopUtils.isCglibProxy(proxy)).isTrue();

        assertThat(((AquilaPageController) proxy).key()).isEqualTo("footer-data");
        assertThat(proxy.name()).isEqualTo("Footer Data");
    }

    @Test
    void unknownOrNoKeyFindsNothing() {
        PageControllers controllers = app.getBean(PageControllers.class);

        assertThat(controllers.find("gone-data")).isEmpty();
        // A template without a controller.
        assertThat(controllers.find(null)).isEmpty();
    }

    @Test
    void nameIsTheClassNameInWordsUnlessOverridden() {
        assertThat(app.getBean(FooterData.class).name()).isEqualTo("Footer Data");
        assertThat(app.getBean(BlogSidebarData.class).name()).isEqualTo("Latest posts beside the page");
    }

    @Test
    void optionsListTheControllersOrderedByName() {
        assertThat(app.getBean(PageControllerOptions.class).options()).containsExactly(
                entry("footer-data", "Footer Data"),
                entry("blog-sidebar-data", "Latest posts beside the page"));
    }

    @Test
    void twoControllersWithOneStoredNameStopStartup() {
        assertThatThrownBy(() -> PageApps.start(SameControllerApp.class))
                .rootCause()
                .isInstanceOf(AquilaStartupException.class)
                .hasMessage("Two page controllers have the stored name \"footer-data\": "
                        + "com.example.pageapp.broken.samecontroller.FooterData and "
                        + "com.example.pageapp.broken.samecontroller.shop.FooterData. Rename one of the classes");
    }
}
