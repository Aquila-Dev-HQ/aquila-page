package com.example.pageapp.welcome;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.PropertySource;

/**
 * A site with a welcome page: a static {@code index.html}, which Spring Boot shows at {@code /}. All test sites share
 * one classpath, so this one keeps its static files in a folder of its own.
 */
@SpringBootApplication
@PropertySource("classpath:/welcome/site.properties")
public class WelcomePagesApp {}
