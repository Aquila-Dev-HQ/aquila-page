package com.example.pageapp.blocks;

import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.template.AquilaPageController;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;

/**
 * A page controller that keeps the name made from its class. {@code @Transactional} makes Spring hand the module a
 * generated subclass of it, a proxy, whose own class name is not the one to store.
 */
@Component
public class FooterData extends AquilaPageController {

    @Override
    @Transactional(readOnly = true)
    public void prepare(AbstractPage page, Model model) {
        model.addAttribute("footerText", "Made with Aquila");
    }
}
