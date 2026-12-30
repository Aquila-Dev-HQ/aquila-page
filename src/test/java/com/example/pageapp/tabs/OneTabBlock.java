package com.example.pageapp.tabs;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.FormTab;

/** Every field on the same tab. */
public class OneTabBlock extends AquilaPageBlock {

    @CmsField
    @FormTab("Look")
    private String first;

    @CmsField
    @FormTab("look")
    private String second;

    public String getFirst() { return first; }
    public void setFirst(String first) { this.first = first; }

    public String getSecond() { return second; }
    public void setSecond(String second) { this.second = second; }
}
