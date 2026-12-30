package com.example.pageapp.tabs;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;

/** Marks nothing. */
public class PlainBlock extends AquilaPageBlock {

    @CmsField
    private String heading;

    @CmsField
    private String text;

    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
}
