package dev.aquilacms.page.web;

import dev.aquilacms.cms.config.AquilaCmsProperties;
import dev.aquilacms.cms.items.values.FieldConverters;
import dev.aquilacms.cms.items.values.ReadContext;
import dev.aquilacms.cms.items.values.ReadMode;
import dev.aquilacms.cms.records.CmsRecordRegistry;
import dev.aquilacms.cms.types.CmsFieldDescriptor;
import dev.aquilacms.cms.types.CmsLabels;
import dev.aquilacms.cms.types.CmsTypeRegistry;
import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.BlockPreparation;
import dev.aquilacms.page.block.BlockViews;
import dev.aquilacms.page.template.AllowedBlock;
import dev.aquilacms.page.template.TemplateSlot;
import dev.aquilacms.page.web.SlotDrawing.Drawable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.BeanFactory;

/** Makes a page's blocks ready to be drawn, while the database can still be asked. */
public class PageBlocks {

    private static final Logger log = LoggerFactory.getLogger(PageBlocks.class);

    private final CmsTypeRegistry types;
    private final CmsRecordRegistry records;
    private final FieldConverters converters;
    private final CmsLabels labels;
    private final AquilaCmsProperties cms;
    private final BeanFactory beans;
    private final BlockViews views;

    public PageBlocks(CmsTypeRegistry types, CmsRecordRegistry records, FieldConverters converters, CmsLabels labels,
            AquilaCmsProperties cms, BeanFactory beans, BlockViews views) {
        this.types = types;
        this.records = records;
        this.converters = converters;
        this.labels = labels;
        this.cms = cms;
        this.beans = beans;
        this.views = views;
    }

    /**
     * The blocks whose slot is set up in the page's template, in the page's order, each after its {@code prepare} has
     * run. The others stay on the page unseen, for when the template is switched back. A block whose class is gone
     * isn't in {@code getBlocks()} at all.
     *
     * <p>Must run in the transaction the page was loaded in.
     */
    List<Drawable> prepare(AbstractPage page) {
        List<Drawable> drawables = new ArrayList<>();
        for (AquilaPageBlock block : page.getBlocks()) {
            Optional<TemplateSlot> slot = page.getTemplate().slot(block.getSlot());
            if (slot.isPresent()) {
                drawables.add(prepare(block, page, slot.get()));
            }
        }
        return drawables;
    }

    private Drawable prepare(AquilaPageBlock block, AbstractPage page, TemplateSlot slot) {
        String type = records.forClass(block.getClass()).name();
        String name = "the block \"" + type + "\" (" + block.getRecordId() + ")";
        try {
            Map<String, Object> variables = BlockPreparation.prepare(block, page, beans);
            return new Drawable(slot.getKey(), views.viewFor(block), cssClass(type, block, slot),
                    publicValues(block, page), variables, name);
        } catch (RuntimeException e) {
            log.error("{}: {} could not be prepared", PageRenderer.describe(page), name, e);
            throw e; // unchanged, so the site's own @ExceptionHandler methods still recognise it
        }
    }

    // The row is looked up for every drawing rather than copied to the block, so an edit of the row shows at once.
    private static String cssClass(String type, AquilaPageBlock block, TemplateSlot slot) {
        String own = slot.row(block.getSource()).map(AllowedBlock::getCssClass).orElse(null);
        return "block block-" + type + (own == null || own.isBlank() ? "" : " " + own.strip());
    }

    /**
     * The block in the shape the CMS's public API gives it: an image with its {@code url}, a link with its title, or
     * null if its target is not published. The CMS converts a list, so the block goes in as a list of one.
     */
    @SuppressWarnings("unchecked") // a list of records is read as a list of maps
    private Map<String, Object> publicValues(AquilaPageBlock block, AbstractPage page) {
        CmsFieldDescriptor blocks = types.forClass(page.getClass()).orElseThrow().field("blocks").orElseThrow();
        var context = new ReadContext(ReadMode.PUBLIC, cms.publicBaseUrl(), types, labels);
        return ((List<Map<String, Object>>) converters.get(blocks.type()).read(List.of(block), blocks, context))
                .getFirst();
    }
}
