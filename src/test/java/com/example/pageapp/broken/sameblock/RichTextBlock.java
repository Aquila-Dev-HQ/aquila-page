package com.example.pageapp.broken.sameblock;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;

public class RichTextBlock extends AquilaPageBlock {

    @CmsField
    private String markdown;

    public String getMarkdown() { return markdown; }
    public void setMarkdown(String markdown) { this.markdown = markdown; }
}
