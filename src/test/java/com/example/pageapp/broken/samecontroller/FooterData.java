package com.example.pageapp.broken.samecontroller;

import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.template.AquilaPageController;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/** Stored as "footer-data", as is {@code shop.FooterData}. */
@Component
public class FooterData extends AquilaPageController {

    @Override
    public void prepare(AbstractPage page, Model model) {}
}
