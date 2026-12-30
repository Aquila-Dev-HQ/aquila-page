package com.example.pageapp.tabs;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.FormTab;

/** Shared fields that keep their tab in every subclass. */
public abstract class TabbedBase extends AquilaPageBlock {

    @CmsField
    @FormTab("Style")
    private String spacing;

    public String getSpacing() { return spacing; }
    public void setSpacing(String spacing) { this.spacing = spacing; }
}
