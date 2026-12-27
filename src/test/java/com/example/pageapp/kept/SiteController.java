package com.example.pageapp.kept;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Two of the site's own routes. A page with the same slug must never be shown instead of them. */
@RestController
public class SiteController {

    @GetMapping("/hello")
    public String hello() { return "hello from the site"; }

    @GetMapping("/taken")
    public String taken() { return "taken by the site"; }
}
