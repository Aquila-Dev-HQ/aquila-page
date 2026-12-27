package com.example.pageapp.replaced;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * A site that replaces the module's page with its own {@link SitePage}. Only the tables differ from a site that keeps
 * the default, so it needs its own migration and has Boot's Flyway switched on by the test.
 */
@SpringBootApplication
public class ReplacedPagesApp {}
