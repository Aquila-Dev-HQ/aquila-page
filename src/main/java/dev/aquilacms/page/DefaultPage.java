package dev.aquilacms.page;

import dev.aquilacms.core.DefaultEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * The page a site gets without writing any code. {@code @DefaultEntity} drops it from JPA when the site has its own
 * entity extending {@link AbstractPage}; the module's migration still creates {@code aquila_page}, which then stays
 * empty. The entity name has a prefix so it can't collide with a site's own "Page" in JPQL.
 */
@Entity(name = "AquilaPage")
@Table(name = "aquila_page")
@DefaultEntity
public class DefaultPage extends AbstractPage {}
