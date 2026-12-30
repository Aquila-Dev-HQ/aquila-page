package com.example.pageapp.tabs;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.FormTab;

/** Three tabs, one of them spelled in three ways. */
public class StyledBlock extends AquilaPageBlock {

    @CmsField
    private String heading;

    @CmsField
    @FormTab("Style")
    private String variant;

    @CmsField
    @FormTab("Content")
    private String note;

    @CmsField
    @FormTab(" style ")
    private String level;

    @CmsField
    @FormTab("Advanced")
    private String anchor;

    @CmsField
    @FormTab("STYLE")
    private String tone;

    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }

    public String getVariant() { return variant; }
    public void setVariant(String variant) { this.variant = variant; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }

    public String getAnchor() { return anchor; }
    public void setAnchor(String anchor) { this.anchor = anchor; }

    public String getTone() { return tone; }
    public void setTone(String tone) { this.tone = tone; }
}
