package com.example.pageapp.root;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** A site that answers {@code /} with a controller of its own. */
@SpringBootApplication
@RestController
public class RootControllerApp {

    @GetMapping("/")
    public String index() { return "the site's own front page"; }
}
