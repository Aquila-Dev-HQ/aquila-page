package dev.aquilacms.page.web;

import dev.aquilacms.page.AbstractPage;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.handler.AbstractHandlerMapping;

/**
 * Sends a request for a published page to {@link PageRenderer}, but only when none of the site's own routes wants it.
 * {@link HomePageHandlerMapping} does the same for {@code /}.
 *
 * <p><b>Handler mappings.</b> For each request Spring MVC asks its {@code HandlerMapping} beans, lowest order first,
 * "who handles this?", and takes the first answer. This one is a catch-all near the end of that order. Unlike a
 * {@code @GetMapping("/{slug}")}, it may look in the database first and answer "not mine" ({@code null}), after which
 * Spring goes on to the next mapping as if this one weren't there.
 *
 * <p><b>The orders</b> in Spring Boot 4.2.0 and Spring 7.1.0, read from their code:
 * <pre>
 *   -1                      RouterFunctionMapping: functional routes
 *    0                      RequestMappingHandlerMapping: every @Controller
 *    1                      view controllers and redirects (WebMvcConfigurer.addViewControllers)
 *    1, after those         HomePageHandlerMapping: "/", if there is a home page
 *    2                      BeanNameUrlHandlerMapping, and WelcomePageHandlerMapping (static/index.html at "/")
 *   LOWEST_PRECEDENCE - 10  WelcomePageNotAcceptableHandlerMapping
 *   LOWEST_PRECEDENCE - 5   this one
 *   LOWEST_PRECEDENCE - 1   static files; it matches every URL and answers the 404 for a missing file
 * </pre>
 */
public class PageHandlerMapping extends AbstractHandlerMapping {

    static final int ORDER = Ordered.LOWEST_PRECEDENCE - 5;

    private final PageUrls urls;
    private final HandlerMethod render;
    private final HandlerMethod redirectHome;

    public PageHandlerMapping(PageUrls urls, PageRenderer renderer) {
        this.urls = urls;
        // "This method of this bean": what Spring itself makes of each @GetMapping method. Answering with one gives a
        // page all a controller action has: its arguments, the site's @ControllerAdvice, a view name as its result.
        this.render = PageRenderer.handlerMethod(renderer);
        this.redirectHome = PageRenderer.redirectHomeMethod(renderer);
        setOrder(ORDER);
    }

    @Override
    protected Object getHandlerInternal(HttpServletRequest request) {
        if (!HttpMethod.GET.matches(request.getMethod()) && !HttpMethod.HEAD.matches(request.getMethod())) {
            return null;
        }
        String path = initLookupPath(request); // the requested path, without the context path
        // Before urls.find, not inside it. PageUrls is a transactional proxy (Spring's wrapper around the bean, which
        // opens the transaction before the method runs), so merely
        // calling it takes a database connection. Every static file and admin file comes past here, and those must
        // keep working while the database is down.
        if (!mayBeAPage(path)) {
            return null;
        }
        Optional<AbstractPage> page = urls.find(path);
        if (page.isEmpty()) {
            return null;
        }
        // The home page asked for by its slug: send the visitor to its one address.
        if (!path.equals(PageUrls.HOME) && urls.of(page.get()).equals(PageUrls.HOME)) {
            return redirectHome;
        }
        request.setAttribute(PageRenderer.PATH, path);
        return render;
    }

    /** Whether the path alone, without asking the database, could be a page's. {@code /} is not this mapping's. */
    protected boolean mayBeAPage(String path) {
        return PageUrls.slugIn(path).isPresent();
    }
}
