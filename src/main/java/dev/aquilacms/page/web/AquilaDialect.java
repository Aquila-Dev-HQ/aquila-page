package dev.aquilacms.page.web;

import java.util.Set;
import org.thymeleaf.dialect.AbstractProcessorDialect;
import org.thymeleaf.processor.IProcessor;

/**
 * The module's own tags for Thymeleaf views, all starting with {@code aquila:}. A dialect is a set of tags and
 * attributes under one prefix; Thymeleaf's own {@code th:} ones are another. Spring Boot adds every dialect that is a
 * bean.
 */
public class AquilaDialect extends AbstractProcessorDialect {

    private static final String PREFIX = "aquila";

    public AquilaDialect() {
        super("Aquila pages", PREFIX, SlotTagProcessor.PRECEDENCE);
    }

    @Override
    public Set<IProcessor> getProcessors(String dialectPrefix) {
        return Set.of(new SlotTagProcessor(dialectPrefix));
    }
}
