package com.example.pageapp.broken.noview;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;

public class PullQuoteBlock extends AquilaPageBlock {

    @CmsField
    private String quote;

    public String getQuote() { return quote; }
    public void setQuote(String quote) { this.quote = quote; }
}
