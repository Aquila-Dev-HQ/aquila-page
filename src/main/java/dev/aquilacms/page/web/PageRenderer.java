package dev.aquilacms.page.web;

import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.PageTemplate;
import dev.aquilacms.page.template.AquilaPageController;
import dev.aquilacms.page.template.PageControllers;
import dev.aquilacms.page.template.TemplateFiles;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.ViewResolver;
import org.springframework.web.servlet.support.RequestContextUtils;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Draws a page: the controller action behind every page URL. It has no {@code @GetMapping}, because
 * {@link PageHandlerMapping} decides which requests come here.
 */
public class PageRenderer {

    private static final Logger log = LoggerFactory.getLogger(PageRenderer.class);

    /** Request attribute in which {@link PageHandlerMapping} leaves the page's path. */
    static final String PATH = "dev.aquilacms.page.web.PageRenderer.path";

    private final PageUrls urls;
    private final TemplateFiles files;
    private final PageControllers controllers;
    private final PageBlocks blocks;

    public PageRenderer(PageUrls urls, TemplateFiles files, PageControllers controllers, PageBlocks blocks) {
        this.urls = urls;
        this.files = files;
        this.controllers = controllers;
        this.blocks = blocks;
    }

    static HandlerMethod handlerMethod(PageRenderer renderer) {
        return new HandlerMethod(renderer,
                ReflectionUtils.findMethod(PageRenderer.class, "render", String.class, Model.class,
                        HttpServletRequest.class));
    }

    static HandlerMethod redirectHomeMethod(PageRenderer renderer) {
        return new HandlerMethod(renderer,
                ReflectionUtils.findMethod(PageRenderer.class, "redirectHome", HttpServletRequest.class));
    }

    /**
     * Answers 302 to {@code /}, for the home page asked for by its slug. Not a permanent redirect: browsers remember
     * those, and another page may be ticked tomorrow. A {@link ResponseEntity} rather than Spring's
     * {@code "redirect:/"}, so that {@code Location} is sent exactly as written here.
     */
    public ResponseEntity<Void> redirectHome(HttpServletRequest request) {
        // The context path is the prefix a site may be deployed under; it is empty for most.
        URI home = URI.create(request.getContextPath() + PageUrls.HOME);
        return ResponseEntity.status(HttpStatus.FOUND).location(home).build();
    }

    /**
     * Fills the model and returns the name of the view, which Spring then draws.
     *
     * <p>The page is looked up again although the mapping has just found it: {@code @Transactional} makes this method
     * one read-only transaction, and only a page loaded inside it can fetch its lazy relations: its template, and
     * whatever else the controller and the blocks need. The view is drawn after the transaction, so what it shows must
     * have been loaded by then.
     */
    @Transactional(readOnly = true)
    public String render(@RequestAttribute(PATH) String path, Model model, HttpServletRequest request) {
        // Empty only if the page was unpublished between the two lookups.
        AbstractPage page = urls.find(path).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        PageTemplate template = page.getTemplate();
        if (!files.exists(template.getFile())) {
            log.error("{} uses the template \"{}\", whose file \"{}\" does not exist", describe(page),
                    template.getName(), template.getFile());
            // Not a 404: the page exists. ResponseStatusException makes Spring MVC answer with that status.
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
        model.addAttribute("page", page);
        model.addAttribute("pageUrls", urls);
        runController(page, template, model);
        // For the slot tags in the file.
        request.setAttribute(SlotDrawing.ATTRIBUTE, new SlotDrawing(page, urls, blocks.prepare(page)));
        return template.getFile();
    }

    private void runController(AbstractPage page, PageTemplate template, Model model) {
        String key = template.getController();
        if (key == null) {
            return;
        }
        AquilaPageController controller = controllers.find(key).orElse(null);
        if (controller == null) {
            // Only extra data is missing, so the visitor still gets the page.
            log.warn("{} uses the template \"{}\", whose controller \"{}\" does not exist; the page is drawn without "
                    + "its data", describe(page), template.getName(), key);
            return;
        }
        try {
            controller.prepare(page, model);
        } catch (RuntimeException e) {
            log.error("{} could not be prepared by the controller \"{}\" of its template \"{}\"", describe(page), key,
                    template.getName(), e);
            throw e; // unchanged, so the site's own @ExceptionHandler methods still recognise it
        }
    }

    static String describe(AbstractPage page) {
        return "Page " + page.getId() + " (\"" + page.getPublication().getSlug() + "\")";
    }

    /**
     * What happens around the drawing of a page's view file, which comes after {@link #render} has returned: the
     * output is buffered, and a failure is logged with the page's name. A {@link HandlerInterceptor} is code around a
     * request: Spring calls {@code postHandle} between the action and the view, and
     * {@code afterCompletion} at the very end, with the exception if there was one.
     */
    static class Drawing implements HandlerInterceptor {

        private static final String PAGE = "dev.aquilacms.page.web.PageRenderer.page";

        private final List<ViewResolver> resolvers;

        /** @param resolvers the site's, in order: the beans that turn a view name into a view */
        Drawing(List<ViewResolver> resolvers) {
            this.resolvers = resolvers;
        }

        @Override
        public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler,
                ModelAndView result) {
            // Not called when render threw, so a failing controller isn't logged a second time.
            if (result != null) {
                request.setAttribute(PAGE, result.getModel().get("page"));
                if (result.getViewName() != null) {
                    result.setView(new BufferedView(result.getViewName(), resolvers));
                }
            }
        }

        @Override
        public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                Exception failure) {
            if (failure != null && request.getAttribute(PAGE) instanceof AbstractPage page) {
                if (request.getAttribute(SlotDrawing.ATTRIBUTE) instanceof SlotDrawing drawing
                        && drawing.current() != null) {
                    log.error("{}: {} could not be drawn", describe(page), drawing.current().name(), failure);
                } else {
                    // The transaction is over, but render has already read the template's row.
                    log.error("{} could not be drawn by its template \"{}\"", describe(page),
                            page.getTemplate().getName(), failure);
                }
            }
            // The server draws the site's error page within the same request, and that is not a page's view.
            request.removeAttribute(SlotDrawing.ATTRIBUTE);
        }
    }

    /**
     * Draws a view into memory and sends it only once it is finished.
     *
     * <p>Boot sets Thymeleaf up to send a view while it is still being drawn. Once the server has sent the first
     * part, status 200 included, a failure further down can't become a 500: the visitor gets half a page and a broken
     * connection. The setting behind that ({@code spring.thymeleaf.servlet.produce-partial-output-while-processing})
     * covers all the site's views, so it is left alone and only pages are buffered, here.
     */
    private record BufferedView(String name, List<ViewResolver> resolvers) implements View {

        @Override
        public void render(Map<String, ?> model, HttpServletRequest request, HttpServletResponse response)
                throws Exception {
            // Stands in for the response and keeps what is written to it. If the view throws, the copy below is never
            // reached, nothing has been sent, and Spring's normal error handling can still answer 500.
            var buffer = new ContentCachingResponseWrapper(response);
            resolve(RequestContextUtils.getLocale(request)).render(model, request, buffer);
            buffer.copyBodyToResponse(); // sets Content-Length as well
        }

        // The same search Spring does for a view name: the first resolver that knows it wins.
        private View resolve(Locale locale) throws Exception {
            for (ViewResolver resolver : resolvers) {
                View view = resolver.resolveViewName(name, locale);
                if (view != null) {
                    return view;
                }
            }
            throw new IllegalStateException("No view resolver knows the view \"" + name + "\"");
        }
    }
}
