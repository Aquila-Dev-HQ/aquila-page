package dev.aquilacms.page.template;

import dev.aquilacms.cms.content.CmsOptions;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/** The choices of a template's controller field: each controller's stored name and label, ordered by label. */
public class PageControllerOptions implements CmsOptions {

    private final PageControllers controllers;

    public PageControllerOptions(PageControllers controllers) {
        this.controllers = controllers;
    }

    @Override
    public Map<String, String> options() {
        Map<String, String> options = new LinkedHashMap<>();
        controllers.all().stream()
                .sorted(Comparator.comparing(AquilaPageController::name, String.CASE_INSENSITIVE_ORDER))
                .forEach(c -> options.put(c.key(), c.name()));
        return options;
    }
}
