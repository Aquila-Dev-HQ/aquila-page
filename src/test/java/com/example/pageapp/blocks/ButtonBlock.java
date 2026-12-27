package com.example.pageapp.blocks;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.LinkRef;
import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.block.AquilaPageBlock;

/** A link to a page, which needs no {@code prepare}: its view asks {@code pageUrls} for the address. */
public class ButtonBlock extends AquilaPageBlock {

    @CmsField
    private String label;

    @CmsField
    private LinkRef<AbstractPage> target;

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public LinkRef<AbstractPage> getTarget() { return target; }
    public void setTarget(LinkRef<AbstractPage> target) { this.target = target; }
}
