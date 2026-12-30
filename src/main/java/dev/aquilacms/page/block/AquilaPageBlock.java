package dev.aquilacms.page.block;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.CmsRecordBase;
import dev.aquilacms.cms.content.RecordModel;

/**
 * One piece of a page, such as a banner or a gallery. A block is a class extending this one, with a {@code @CmsField}
 * per input, and a view file named after it: {@code HeroBlock} is drawn by {@code templates/blocks/hero.html}, unless
 * {@link #viewName} names another. A site's own blocks need no registration.
 *
 * <p>It is data, not a Spring bean and not an entity: it has no table, and is stored as JSON inside its page. So
 * nothing can be injected into it; see {@link BlockContext#bean}.
 *
 * <p>{@code @CmsRecordBase} is what lets one list hold blocks of different classes. The suffix is left off the stored
 * name: {@code HeroBlock} is {@code hero}.
 */
@CmsRecordBase(suffix = "Block")
public abstract class AquilaPageBlock extends RecordModel {

    // The key of the slot this block is in.
    @CmsField
    private String slot;

    // The record id of the row, in the template's list of allowed blocks, that this block was added from. An id and
    // not a copy of the row's name and class, so a later edit of the row reaches the blocks already placed.
    @CmsField
    private String source;

    /**
     * Loads data for the block's view, just before the page is drawn. It runs in the page's read-only transaction, and
     * the view after it, so read here whatever lazy relations the view needs. Does nothing unless overridden.
     */
    protected void prepare(BlockContext context) {}

    /**
     * Which view draws this block, such as {@code blocks/hero--dark}. It is asked for each placed block when a page is
     * drawn, after {@link #prepare}, so it can use what that loaded. Null, which is what it returns unless overridden,
     * means the view named after the class.
     *
     * <p>The name may have at most 200 of the characters {@code a-z}, {@code A-Z}, {@code 0-9}, {@code -} and
     * {@code _}, with single slashes between the parts, which count too. A name of any other shape, or of a view that
     * does not exist, is not used: the block is drawn with the view named after the class, and the log says so.
     *
     * <p>Never return a stored value without checking it against what you offer, because whoever edits the page could
     * otherwise choose any view of the site.
     */
    protected String viewName() {
        return null;
    }

    public String getSlot() { return slot; }
    public void setSlot(String slot) { this.slot = slot; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
}
