package dev.aquilacms.page;

import dev.aquilacms.cms.controller.dto.ItemRequest;
import dev.aquilacms.cms.items.ItemService;
import dev.aquilacms.cms.items.RevisionService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Starts test sites and edits their pages and templates. These methods call the CMS's services, as its admin API
 * does, so a test needs no login. Each call is one committed transaction, as one HTTP request would be.
 */
public final class PageApps {

    private static final String TYPE = "page";
    private static final String TEMPLATE_TYPE = "page-template";
    private static final String CONTENT = "Content Page";

    private PageApps() {}

    /**
     * Starts a site on a new, empty H2 database and a free port; close it when done.
     *
     * @param properties settings as {@code name=value}; they beat the test {@code application.yml} and the two
     *                   settings made here
     */
    public static ConfigurableApplicationContext start(Class<?> app, String... properties) {
        Map<String, String> settings = new LinkedHashMap<>();
        settings.put("spring.datasource.url", "jdbc:h2:mem:" + UUID.randomUUID());
        settings.put("server.port", "0");
        for (String property : properties) {
            String[] parts = property.split("=", 2);
            settings.put(parts[0], parts[1]);
        }
        // Command-line arguments, because they beat application.yml. A map first: Spring joins a repeated argument
        // into one comma-separated value rather than letting the last one win.
        return new SpringApplicationBuilder(app)
                .run(settings.entrySet().stream().map(e -> "--" + e.getKey() + "=" + e.getValue()).toArray(String[]::new));
    }

    /** Where the started site answers, without a trailing slash. */
    public static String baseUrl(ApplicationContext ctx) {
        // Spring Boot publishes the port the web server really got under this name.
        return "http://localhost:" + ctx.getEnvironment().getRequiredProperty("local.server.port");
    }

    /**
     * The id of the site's "Content Page", the template of most test pages: drawn by {@code pages/content.html}, with
     * no controller and no slots. Made the first time a site is asked for it.
     */
    public static long contentTemplate(ApplicationContext ctx) {
        List<Long> found = ctx.getBean(JdbcTemplate.class)
                .queryForList("select id from aquila_page_template where name = ?", Long.class, CONTENT);
        return found.isEmpty() ? createTemplate(ctx, CONTENT, "pages/content") : found.getFirst();
    }

    /** A new template with this file, such as {@code pages/content}, and nothing else. */
    public static long createTemplate(ApplicationContext ctx, String name, String file) {
        return createTemplate(ctx, Map.of("name", name, "file", file));
    }

    /** A new template. {@code data} is the form, field name to value. */
    public static long createTemplate(ApplicationContext ctx, Map<String, Object> data) {
        return ctx.getBean(ItemService.class).create(TEMPLATE_TYPE, new ItemRequest(null, data)).entity().getId();
    }

    /** Saves the whole form of a template, which is live at once. Rows keep the {@code _id} they are sent with. */
    public static void updateTemplate(ApplicationContext ctx, long id, Map<String, Object> data) {
        ctx.getBean(ItemService.class).update(TEMPLATE_TYPE, id, new ItemRequest(null, data));
    }

    /**
     * A new draft. {@code data} is the form, field name to value. A {@code null} slug is made from the title, with
     * "-2", "-3" and so on if that is taken; a given slug that is taken is refused.
     */
    public static long createPage(ApplicationContext ctx, String slug, Map<String, Object> data) {
        return ctx.getBean(ItemService.class).create(TYPE, new ItemRequest(slug, data)).entity().getId();
    }

    /**
     * Saves the form; the slug stays. {@code data} is the whole form, so a field left out is cleared. On a published
     * page the edit becomes its pending revision and the live row is untouched until {@link #publish}.
     */
    public static void update(ApplicationContext ctx, long id, Map<String, Object> data) {
        ctx.getBean(ItemService.class).update(TYPE, id, new ItemRequest(null, data));
    }

    public static void publish(ApplicationContext ctx, long id) {
        ctx.getBean(RevisionService.class).publish(TYPE, id);
    }

    public static void unpublish(ApplicationContext ctx, long id) {
        ctx.getBean(RevisionService.class).unpublish(TYPE, id);
    }

    public static void trash(ApplicationContext ctx, long id) {
        ctx.getBean(ItemService.class).trash(TYPE, id);
    }

    public static void restore(ApplicationContext ctx, long id) {
        ctx.getBean(ItemService.class).restore(TYPE, id);
    }
}
