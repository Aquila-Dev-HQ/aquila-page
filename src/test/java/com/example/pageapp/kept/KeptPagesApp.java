package com.example.pageapp.kept;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * A site that keeps the module's own page: it adds the dependency and nothing else. Like every test site it lives
 * outside {@code dev.aquilacms}, so the module has to register itself through auto-configuration, as in a real site.
 */
@SpringBootApplication
public class KeptPagesApp {}
