package com.example.pageapp.umlaut;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;

public class ÜbersichtBlock extends AquilaPageBlock {

    @CmsField
    private String heading;

    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }
}
