package dev.aquilacms.page.web;

import dev.aquilacms.page.AbstractPage;
import java.util.List;
import java.util.Map;

/**
 * The blocks of the page a request is drawing. {@link PageRenderer} leaves it in a request attribute, where the slot
 * tag finds it: a tag is one object for all requests, so it can't be handed them itself.
 */
final class SlotDrawing {

    /** The request attribute. Absent when the view being drawn is not a page's. */
    static final String ATTRIBUTE = "dev.aquilacms.page.web.SlotDrawing";

    /**
     * One block, ready to be drawn.
     *
     * @param slot      the key of its slot
     * @param view      its view name, {@code blocks/hero}
     * @param cssClass  the whole class attribute of the element around it: {@code block block-hero banner-lg}
     * @param block     its values as the public may see them, for the view's {@code block}
     * @param variables what its {@code prepare} put aside for the view
     * @param name      how the log names it: {@code the block "hero" (k3f9x2ab41qz)}
     */
    record Drawable(String slot, String view, String cssClass, Map<String, Object> block,
            Map<String, Object> variables, String name) {}

    private final AbstractPage page;
    private final PageUrls urls;
    private final List<Drawable> drawables;
    private Drawable current;

    SlotDrawing(AbstractPage page, PageUrls urls, List<Drawable> drawables) {
        this.page = page;
        this.urls = urls;
        this.drawables = drawables;
    }

    AbstractPage page() {
        return page;
    }

    PageUrls urls() {
        return urls;
    }

    List<Drawable> in(String slot) {
        return drawables.stream().filter(drawable -> drawable.slot().equals(slot)).toList();
    }

    /** The block whose view is being drawn, or was when it failed; null between blocks. */
    Drawable current() {
        return current;
    }

    void setCurrent(Drawable current) {
        this.current = current;
    }
}
