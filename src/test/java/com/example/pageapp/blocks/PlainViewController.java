package com.example.pageapp.blocks;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** A route of the site whose view has a slot tag by mistake: no page is being drawn there. */
@Controller
public class PlainViewController {

    @GetMapping("/plain/view")
    public String view() { return "not-a-page"; }
}
