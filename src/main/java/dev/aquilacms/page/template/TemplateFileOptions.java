package dev.aquilacms.page.template;

import dev.aquilacms.cms.content.CmsOptions;
import java.util.LinkedHashMap;
import java.util.Map;

/** The choices of a template's file field: the view name of each template file, which is also its label. */
public class TemplateFileOptions implements CmsOptions {

    private final TemplateFiles files;

    public TemplateFileOptions(TemplateFiles files) {
        this.files = files;
    }

    @Override
    public Map<String, String> options() {
        Map<String, String> options = new LinkedHashMap<>();
        files.all().forEach(file -> options.put(file.view(), file.view()));
        return options;
    }
}
