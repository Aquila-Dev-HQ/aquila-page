package com.example.pageapp.broken.blanktab;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.FormTab;

public class BlankTabBlock extends AquilaPageBlock {

    @CmsField
    @FormTab("  ")
    private String heading;

    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }
}
