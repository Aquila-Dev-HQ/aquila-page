package dev.aquilacms.page.template;

import dev.aquilacms.page.template.TemplateFiles.TemplateFile;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tells the admin which slots each template file draws, for the hints on a template's form. It needs a logged-in admin
 * without saying so here: the CMS's security chain covers every URL under /cms.
 */
// @RestController: a controller whose return values are sent as JSON and not taken as view names.
// @RequestMapping: the URL its methods share.
@RestController
@RequestMapping("/cms/api/admin/page/template-files")
public class TemplateFilesAdminController {

    private final TemplateFiles files;

    public TemplateFilesAdminController(TemplateFiles files) {
        this.files = files;
    }

    @GetMapping
    public List<TemplateFile> list() {
        return files.all();
    }
}
