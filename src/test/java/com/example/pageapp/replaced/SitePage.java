package com.example.pageapp.replaced;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.AbstractPage;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * The site's own page. Extending {@link AbstractPage} directly is what drops {@code DefaultPage} from JPA; it is
 * still the CMS type "page", inherited from the base. No setting names this class as the page: it is found because it
 * extends the base.
 */
@Entity
@Table(name = "site_page")
public class SitePage extends AbstractPage {

    @CmsField
    private String heroColour;

    public String getHeroColour() { return heroColour; }
    public void setHeroColour(String heroColour) { this.heroColour = heroColour; }
}
