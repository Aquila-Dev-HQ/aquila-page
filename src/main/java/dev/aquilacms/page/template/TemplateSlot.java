package dev.aquilacms.page.template;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.RecordModel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One slot of a template: a place in its file where a content manager puts blocks, and the blocks allowed there. It is
 * a record, stored inside the template's row and not in a table of its own.
 */
public class TemplateSlot extends RecordModel {

    /** What a slot's key looks like, here and in the {@code name} of a file's slot tag. */
    static final String KEY = "[a-z0-9-]+";

    @CmsField(help = "The name of the slot in the template file: <aquila:slot name=\"...\"/>")
    @NotBlank
    @Size(max = 100)
    @Pattern(regexp = KEY, message = "may only hold lower-case letters, digits and hyphens")
    private String key;

    // The heading the content manager sees; without one it is the key.
    @CmsField
    @Size(max = 200)
    private String label;

    // In the order of the content manager's "Add block" menu.
    @CmsField(label = "Blocks allowed in this slot")
    private List<AllowedBlock> blocks = new ArrayList<>();

    /** The row a block was added from, by its record id; empty when it has been removed since. */
    public Optional<AllowedBlock> row(String recordId) {
        return blocks.stream().filter(row -> row.getRecordId().equals(recordId)).findFirst();
    }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public List<AllowedBlock> getBlocks() { return blocks; }
    public void setBlocks(List<AllowedBlock> blocks) { this.blocks = blocks; }
}
