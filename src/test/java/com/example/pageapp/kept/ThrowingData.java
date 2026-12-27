package com.example.pageapp.kept;

import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.template.AquilaPageController;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/** A page controller with a bug. */
@Component
public class ThrowingData extends AquilaPageController {

    @Override
    public void prepare(AbstractPage page, Model model) {
        throw new IllegalStateException("prepare went wrong");
    }
}
