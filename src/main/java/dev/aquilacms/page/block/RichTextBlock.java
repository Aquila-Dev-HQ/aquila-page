package dev.aquilacms.page.block;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.CmsFieldType;
import jakarta.validation.constraints.Size;

/** Formatted text: the one block the module ships, so that a new site has something to place. */
public class RichTextBlock extends AquilaPageBlock {

    @CmsField(type = CmsFieldType.RICH_TEXT)
    @Size(max = 200000)
    private String text;

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
}
