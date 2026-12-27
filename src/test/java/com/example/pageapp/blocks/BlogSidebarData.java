package com.example.pageapp.blocks;

import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.template.AquilaPageController;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/** A page controller with a label of its own, which sorts after "Footer Data" while its key sorts before. */
@Component
public class BlogSidebarData extends AquilaPageController {

    @Override
    public String name() {
        return "Latest posts beside the page";
    }

    @Override
    public void prepare(AbstractPage page, Model model) {
        model.addAttribute("sidebarTitle", "Latest posts");
    }
}
