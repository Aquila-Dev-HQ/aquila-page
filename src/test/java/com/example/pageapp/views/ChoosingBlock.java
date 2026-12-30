package com.example.pageapp.views;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.BlockContext;

/**
 * A block whose stored {@code look} picks its view. A {@code look} beginning with {@code raw:} is handed over as it is,
 * which a real block should never do: it is how the tests give the module names a careless block might.
 */
public class ChoosingBlock extends AquilaPageBlock {

    private static final String RAW = "raw:";

    @CmsField
    private String heading;

    @CmsField
    private String look;

    // Set in prepare and not stored: it shows that viewName is asked afterwards.
    private transient String chosen;

    @Override
    protected void prepare(BlockContext context) {
        chosen = look;
    }

    @Override
    protected String viewName() {
        if (look == null) {
            return null;
        }
        return look.startsWith(RAW) ? look.substring(RAW.length()) : "blocks/choosing--" + chosen;
    }

    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }

    public String getLook() { return look; }
    public void setLook(String look) { this.look = look; }
}
