package com.example.pageapp.override;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * A site with its own view for the module's rich-text block. All test sites share one classpath, so this one's
 * templates are in a folder of their own ({@code com/example/pageapp/override/templates}), which the test puts in front
 * of the classpath for this site only.
 */
@SpringBootApplication
public class OverrideApp {}
