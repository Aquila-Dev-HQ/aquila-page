package dev.aquilacms.page;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.CmsRecords;
import dev.aquilacms.cms.content.CmsType;
import dev.aquilacms.core.Model;
import dev.aquilacms.page.template.PageControllerOptions;
import dev.aquilacms.page.template.TemplateFileOptions;
import dev.aquilacms.page.template.TemplateSlot;
import dev.aquilacms.page.template.UniqueSlotKeys;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One way of drawing a page, made in the CMS and chosen on each page: the file that draws it, perhaps a page controller
 * that loads data for it, and the slots of the file with the blocks each allows.
 *
 * <p>It is an ordinary content type with a table of its own, except that it has no draft and no trash: a change is live
 * as soon as it is saved, and a delete is permanent. The CMS refuses to delete one that a page uses.
 *
 * <p>The entity name has a prefix so it can't collide with a site's own "PageTemplate" in JPQL.
 */
@Entity(name = "AquilaPageTemplate")
@Table(name = "aquila_page_template")
@CmsType(apiId = "page-template", name = "Template", plural = "Templates", publicApi = false)
@UniqueSlotKeys
public class PageTemplate extends Model {

    @CmsField(title = true)
    @NotBlank
    @Size(max = 200)
    @Column(length = 200)
    private String name;

    // A view name, such as pages/content. The database can't know when the file is removed, so whoever draws a page
    // has to allow for a name without a file; the same goes for the controller below.
    @CmsField(listed = true, options = TemplateFileOptions.class)
    @NotBlank
    @Size(max = 200)
    @Column(length = 200)
    private String file;

    // The stored name of a page controller, such as blog-footer-data; null for a template without one.
    @CmsField(listed = true, options = PageControllerOptions.class)
    @Size(max = 200)
    @Column(length = 200)
    private String controller;

    // One JSON column with all slots and their rows, rather than two more tables.
    @CmsField
    @CmsRecords
    @Column(length = 200000)
    private List<TemplateSlot> slots = new ArrayList<>();

    /** The slot with this key; empty when it was never set up, or has been removed since a block was put in it. */
    public Optional<TemplateSlot> slot(String key) {
        return slots.stream().filter(slot -> slot.getKey() != null && slot.getKey().equals(key)).findFirst();
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getFile() { return file; }
    public void setFile(String file) { this.file = file; }

    public String getController() { return controller; }
    public void setController(String controller) { this.controller = controller; }

    public List<TemplateSlot> getSlots() { return slots; }
    public void setSlots(List<TemplateSlot> slots) { this.slots = slots; }
}
