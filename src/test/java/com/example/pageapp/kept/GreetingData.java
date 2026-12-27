package com.example.pageapp.kept;

import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.template.AquilaPageController;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/** Adds something of its own for {@code pages/preparing.html} to show. */
@Component
public class GreetingData extends AquilaPageController {

    @Override
    public void prepare(AbstractPage page, Model model) {
        model.addAttribute("greeting", "Welcome to " + page.getTitle());
    }
}
