package dev.aquilacms.page;

import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;

/**
 * Where the site keeps its view files, by Thymeleaf's own settings: a view's file is {@code spring.thymeleaf.prefix} +
 * view name + {@code spring.thymeleaf.suffix}. With Boot's defaults, {@code pages/content} is
 * {@code classpath:/templates/pages/content.html}.
 */
public final class ViewFiles {

    private final String prefix;
    private final String suffix;
    private final ResourceLoader resources;

    public ViewFiles(Environment environment, ResourceLoader resources) {
        // The defaults are Spring Boot's.
        this.prefix = environment.getProperty("spring.thymeleaf.prefix", "classpath:/templates/");
        this.suffix = environment.getProperty("spring.thymeleaf.suffix", ".html");
        this.resources = resources;
    }

    public String prefix() {
        return prefix;
    }

    public String suffix() {
        return suffix;
    }

    /** The file's address, whether or not it exists: {@code classpath:/templates/blocks/hero.html}. */
    public String locationOf(String view) {
        return prefix + view + suffix;
    }

    /** Whether the view has a file. It looks at that one address and reads nothing. */
    public boolean exists(String view) {
        return resources.getResource(locationOf(view)).exists();
    }
}
