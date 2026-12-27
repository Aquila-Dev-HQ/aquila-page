package dev.aquilacms.page.web;

/**
 * Shows the home page at {@code /}. It does what {@link PageHandlerMapping} does (see there for what a handler mapping
 * is, and for the orders), but for {@code /} alone and earlier: a ticked home page beats the site's welcome page, which
 * the other pages come after. Without a home page it answers "not mine", and the welcome page is shown as usual.
 */
public class HomePageHandlerMapping extends PageHandlerMapping {

    /**
     * After the controllers (0), before the welcome page (2). View controllers have 1 as well, and no number lies
     * between them and the welcome page. Spring keeps mappings with equal orders as their beans were registered, and
     * Boot's come first because AquilaPageAutoConfiguration is declared to run after WebMvcAutoConfiguration. So a
     * view controller for {@code /} still wins.
     */
    static final int ORDER = 1;

    public HomePageHandlerMapping(PageUrls urls, PageRenderer renderer) {
        super(urls, renderer);
        setOrder(ORDER);
    }

    @Override
    protected boolean mayBeAPage(String path) {
        return path.equals(PageUrls.HOME);
    }
}
