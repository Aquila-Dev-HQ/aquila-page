package dev.aquilacms.page.template;

import static org.assertj.core.api.Assertions.assertThat;

import dev.aquilacms.page.PageTemplate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Finding a placed block's slot and row again in its template. */
class PageTemplateTest {

    @Test
    void slotIsFoundByItsKeyAndRowByItsRecordId() {
        AllowedBlock large = new AllowedBlock();
        AllowedBlock small = new AllowedBlock();
        TemplateSlot content = slot("content");
        content.setBlocks(List.of(large, small));
        PageTemplate template = new PageTemplate();
        template.setSlots(List.of(slot(null), content, slot("sidebar")));

        assertThat(template.slot("content")).containsSame(content);
        assertThat(content.row(small.getRecordId())).containsSame(small);

        assertThat(template.slot("footer")).isEmpty();
        assertThat(content.row("removed")).isEmpty();
        // A block that something other than the page editor stored may name neither.
        assertThat(template.slot(null)).isEmpty();
        assertThat(content.row(null)).isEmpty();
    }

    private static TemplateSlot slot(String key) {
        TemplateSlot slot = new TemplateSlot();
        slot.setKey(key);
        return slot;
    }
}
