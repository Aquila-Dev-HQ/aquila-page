package com.example.pageapp.extended;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.core.Extends;
import dev.aquilacms.core.Model;
import dev.aquilacms.page.AbstractPage;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Size;

/**
 * Adds a field to every page without touching the page's class: an entity in a table of its own, one-to-one with the
 * page, whose primary key is the page's id. Both places name the base, so it works whichever page class is live.
 */
@Entity
@Table(name = "page_seo")
@Extends(AbstractPage.class)
public class PageSeo extends Model {

    // @MapsId: my primary key is the page's. The @JoinColumn keeps that shared column called "id".
    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "id")
    private AbstractPage target;

    @CmsField
    @Size(max = 160)
    private String metaDescription;

    public AbstractPage getTarget() { return target; }
    public void setTarget(AbstractPage target) { this.target = target; }

    public String getMetaDescription() { return metaDescription; }
    public void setMetaDescription(String metaDescription) { this.metaDescription = metaDescription; }
}
