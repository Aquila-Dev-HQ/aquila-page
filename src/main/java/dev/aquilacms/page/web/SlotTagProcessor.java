package dev.aquilacms.page.web;

import dev.aquilacms.page.template.TemplateFiles;
import dev.aquilacms.page.web.SlotDrawing.Drawable;
import java.io.StringWriter;
import org.springframework.web.util.HtmlUtils;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.IEngineContext;
import org.thymeleaf.context.ITemplateContext;
import org.thymeleaf.context.IWebContext;
import org.thymeleaf.exceptions.TemplateProcessingException;
import org.thymeleaf.model.IProcessableElementTag;
import org.thymeleaf.processor.element.AbstractElementTagProcessor;
import org.thymeleaf.processor.element.IElementTagStructureHandler;
import org.thymeleaf.templatemode.TemplateMode;

/**
 * {@code <aquila:slot name="content"/>}: draws the blocks the page has in that slot, in the place of the tag. Around
 * each block's view it writes {@code <div class="block block-hero banner-lg">}; an empty slot writes nothing.
 *
 * <p>A tag processor is the code behind a tag. Thymeleaf calls
 * {@link #doProcess} each time it meets the tag.
 */
class SlotTagProcessor extends AbstractElementTagProcessor {

    /** Higher runs later. After Thymeleaf's own dialect (1000), so that a {@code th:if} on the tag is obeyed. */
    static final int PRECEDENCE = 10_000;

    SlotTagProcessor(String dialectPrefix) {
        // "slot", with the prefix, whatever attributes it has.
        super(TemplateMode.HTML, dialectPrefix, "slot", true, null, false, PRECEDENCE);
    }

    @Override
    protected void doProcess(ITemplateContext context, IProcessableElementTag tag,
            IElementTagStructureHandler structure) {
        SlotDrawing drawing = drawingIn(context);
        if (drawing == null) {
            throw new TemplateProcessingException("<aquila:slot> only works in a page template (a file in "
                    + "templates/pages, drawn for a page): no page is being drawn here");
        }
        if (drawing.current() != null) {
            // Its blocks could include the one being drawn, without end.
            throw new TemplateProcessingException("<aquila:slot> only works in a page template: a block's view can't "
                    + "have slots of its own");
        }
        var html = new StringWriter();
        TemplateFiles.slotName(tag.getAttributeValue("name")).ifPresent(slot -> {
            for (Drawable block : drawing.in(slot)) {
                draw(block, drawing, context, html);
            }
        });
        // false: this is finished HTML, with nothing left for Thymeleaf to process.
        structure.replaceWith(html.toString(), false);
    }

    private static SlotDrawing drawingIn(ITemplateContext context) {
        // A view drawn without a request, such as an e-mail, has no web context.
        return context instanceof IWebContext web
                && web.getExchange().getAttributeValue(SlotDrawing.ATTRIBUTE) instanceof SlotDrawing drawing
                ? drawing : null;
    }

    private static void draw(Drawable block, SlotDrawing drawing, ITemplateContext context, StringWriter html) {
        // If the view fails this stays set, which is how the log can say which block it was.
        drawing.setCurrent(block);
        // The view sees the page template's variables, plus its own on a level above them.
        // decreaseLevel takes those away again, so the next block doesn't see them. Every context Thymeleaf hands to a
        // tag is an IEngineContext; the interface it is declared as just can't be written to.
        IEngineContext variables = (IEngineContext) context;
        variables.increaseLevel();
        try {
            variables.setVariables(block.variables());
            variables.setVariable("block", block.block());
            variables.setVariable("page", drawing.page());
            variables.setVariable("pageUrls", drawing.urls());
            html.write("<div class=\"" + HtmlUtils.htmlEscape(block.cssClass()) + "\">");
            // No template mode: the resolver that finds the file knows it.
            context.getConfiguration().getTemplateManager()
                    .parseAndProcess(new TemplateSpec(block.view(), (TemplateMode) null), context, html);
            html.write("</div>");
        } finally {
            variables.decreaseLevel();
        }
        drawing.setCurrent(null);
    }
}
