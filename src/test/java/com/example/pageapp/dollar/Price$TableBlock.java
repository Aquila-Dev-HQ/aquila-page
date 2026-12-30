package com.example.pageapp.dollar;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;

public class Price$TableBlock extends AquilaPageBlock {

    @CmsField
    private String heading;

    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }
}
