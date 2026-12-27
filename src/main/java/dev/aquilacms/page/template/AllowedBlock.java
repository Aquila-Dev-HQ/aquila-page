package dev.aquilacms.page.template;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.RecordModel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * One row of a slot's list of allowed blocks: a block type, with the name and the CSS class that blocks added from this
 * row get. A type may have several rows in a slot, such as a "Large banner" and a "Small banner".
 *
 * <p>A placed block remembers the row's record id, so the name and class can be changed here for every page at once.
 */
public class AllowedBlock extends RecordModel {

    @CmsField(options = BlockTypeOptions.class)
    @NotBlank
    private String block;

    // What the content manager sees; without one it is the block type's own label.
    @CmsField
    @Size(max = 200)
    private String name;

    // One class or several with spaces between them, for the element around the block. Nothing that could end the
    // class attribute is allowed.
    @CmsField(label = "CSS class")
    @Size(max = 200)
    @Pattern(regexp = "[A-Za-z0-9_ -]*", message = "may only hold letters, digits, hyphens, underscores and spaces")
    private String cssClass;

    public String getBlock() { return block; }
    public void setBlock(String block) { this.block = block; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCssClass() { return cssClass; }
    public void setCssClass(String cssClass) { this.cssClass = cssClass; }
}
