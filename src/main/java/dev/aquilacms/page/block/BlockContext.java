package dev.aquilacms.page.block;

import dev.aquilacms.page.AbstractPage;

/** What a block can use in {@link AquilaPageBlock#prepare}. */
public interface BlockContext {

    /** The page being drawn. */
    AbstractPage page();

    /**
     * Gives this block's view a variable: after {@code put("posts", list)} the view can read {@code ${posts}}. Other
     * blocks and the page's own template don't see it. The names {@code block}, {@code page} and {@code pageUrls} are
     * taken.
     */
    void put(String name, Object value);

    /**
     * A bean of the site, such as a repository: {@code context.bean(BlogPostRepository.class)}. A bean is an object
     * that Spring creates and manages. A block asks for its beans because the CMS creates it from stored data, so
     * Spring has no chance to pass them to its constructor.
     */
    <T> T bean(Class<T> type);
}
