package dev.aquilacms.page.config;

import dev.aquilacms.cms.admin.AdminPlugin;
import dev.aquilacms.cms.config.AquilaCmsAutoConfiguration;
import dev.aquilacms.cms.content.CmsRecordClasses;
import dev.aquilacms.core.migrate.ModuleMigrations;
import dev.aquilacms.page.block.BlockTabs;
import dev.aquilacms.page.block.BlockTabsAdminController;
import dev.aquilacms.page.block.BlockViews;
import dev.aquilacms.page.block.RichTextBlock;
import dev.aquilacms.page.template.BlockTypeOptions;
import dev.aquilacms.page.template.PageControllerOptions;
import dev.aquilacms.page.template.PageControllers;
import dev.aquilacms.page.template.TemplateFileOptions;
import dev.aquilacms.page.template.TemplateFiles;
import dev.aquilacms.page.template.TemplateFilesAdminController;
import dev.aquilacms.page.web.HomePageKeeper;
import dev.aquilacms.page.web.PageBlocks;
import dev.aquilacms.page.web.PageRenderer;
import dev.aquilacms.page.web.PageUrls;
import dev.aquilacms.page.web.PageWebConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Switches the page module on in any site that has it on the classpath. This is Spring Boot's auto-configuration: Boot
 * reads this class's name from META-INF/spring/...AutoConfiguration.imports in our jar.
 *
 * <p>{@code @ConditionalOnProperty}: {@code aquila.page.enabled=false} skips everything here, the annotations included,
 * so Hibernate never hears of the module's entities and no table is made. Unset means on. The module also follows the
 * CMS's own conditions (a servlet web app, {@code aquila.cms.enabled} not false): pages without the CMS can't be edited.
 */
// after: the CMS this module builds on. before: our entity package must be registered before Hibernate and Spring Data
// read the list of packages to scan. after Spring MVC's own: HomePageHandlerMapping relies on it (see its ORDER).
@AutoConfiguration(after = {AquilaCmsAutoConfiguration.class, WebMvcAutoConfiguration.class},
        before = {HibernateJpaAutoConfiguration.class, DataJpaRepositoriesAutoConfiguration.class})
// Only in a servlet web application: a command-line program with the CMS on its classpath has no URLs to serve
// pages at.
@ConditionalOnWebApplication(type = Type.SERVLET)
@ConditionalOnProperty(prefix = "aquila.cms", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(prefix = "aquila.page", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(AquilaPageProperties.class)
// Adds dev.aquilacms.page to the packages Boot scans for @Entity classes, beside the site's own, so the site needs no
// @EntityScan. Beans are not scanned: the module's are listed in @Import.
@AutoConfigurationPackage(basePackages = "dev.aquilacms.page")
// Makes each class a bean, an object that Spring creates and manages. A list, because a site scans only its own
// packages for @Component, never a module's.
@Import({PageUrls.class, PageRenderer.class, PageBlocks.class, PageWebConfiguration.class, HomePageKeeper.class,
        BlockViews.class, BlockTypeOptions.class, PageControllers.class, PageControllerOptions.class,
        TemplateFiles.class, TemplateFileOptions.class, TemplateFilesAdminController.class, BlockTabs.class,
        BlockTabsAdminController.class})
public class AquilaPageAutoConfiguration {

    // Says "this module ships migrations, in db/aquila-page/<vendor>"; aquila-core runs them before Hibernate starts.
    // static, so Spring can call it without first creating this class (see ModuleMigrations).
    @Bean
    static ModuleMigrations aquilaPageMigrations() {
        return new ModuleMigrations("aquila-page");
    }

    // Says "this module has its own admin screens" (built from admin/ into the jar), so the admin app loads them.
    @Bean
    AdminPlugin aquilaPageAdminPlugin() {
        return new AdminPlugin("page");
    }

    // The blocks this module ships. A site's own are found by themselves; a module lists its classes.
    @Bean
    CmsRecordClasses aquilaPageBlockClasses() {
        return CmsRecordClasses.of(RichTextBlock.class);
    }
}
