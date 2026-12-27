package dev.aquilacms.page.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The module's settings, {@code aquila.page.*} in application.yml. Spring fills the record from them at startup:
 * {@code aquila.page.enabled} becomes {@code enabled}.
 *
 * @param enabled {@code false} switches the whole module off: no page type, no table, no migrations
 */
@ConfigurationProperties("aquila.page")
public record AquilaPageProperties(@DefaultValue("true") boolean enabled) {}
