package com.example.pageapp.broken.samecontroller.shop;

import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.template.AquilaPageController;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/**
 * The same class name in another package. It needs a bean name of its own: without one Spring itself stops the start,
 * because both beans would be called "footerData".
 */
@Component("shopFooterData")
public class FooterData extends AquilaPageController {

    @Override
    public void prepare(AbstractPage page, Model model) {}
}
