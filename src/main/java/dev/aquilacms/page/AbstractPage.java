package dev.aquilacms.page;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.CmsRecords;
import dev.aquilacms.cms.content.CmsType;
import dev.aquilacms.cms.content.Publication;
import dev.aquilacms.cms.content.Publishable;
import dev.aquilacms.cms.content.SoftDeletable;
import dev.aquilacms.cms.content.SoftDeletion;
import dev.aquilacms.core.Model;
import dev.aquilacms.page.block.AquilaPageBlock;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;

/**
 * What every page has, whichever entity holds it. {@link DefaultPage} is the one the module ships; a site replaces it
 * with its own {@code @Entity} extending this class, so module code asks the {@code EntityRegistry} for the active
 * class and never names {@code DefaultPage}.
 *
 * <p>{@code @MappedSuperclass}: no table of its own, the fields become columns of the subclass's table.
 * {@code @CmsType} is here so that a site's replacement is the same content type, {@code page}, without repeating it.
 */
@MappedSuperclass
@CmsType(apiId = "page", name = "Page", plural = "Pages")
public abstract class AbstractPage extends Model implements Publishable, SoftDeletable {

    @CmsField(title = true, listed = true, searchable = true)
    @NotBlank
    @Size(max = 200)
    private String title;

    // The template that draws the page: many pages may share one (@ManyToOne). LAZY: its row is only read when
    // something asks for more than its id, which has to happen inside a transaction. The CMS sees the relation, and
    // so refuses to delete a template that a page uses.
    @CmsField(listed = true)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    @NotNull
    private PageTemplate template;

    // The blocks of all slots in one list; each block knows its slot. One JSON column, because a block is data and not
    // an entity. The length is close to H2's limit for a varchar (1,048,576); PostgreSQL's is ten times that.
    @CmsField
    @CmsRecords
    @Column(length = 1000000)
    private List<AquilaPageBlock> blocks = new ArrayList<>();

    // Named explicitly, so the column is home_page whatever naming strategy the site configures.
    @CmsField(label = "Home page?", listed = true)
    @Column(name = "home_page")
    private boolean homePage;

    // @Embedded: the embeddable's fields are columns of this table.
    @Embedded
    private Publication publication = new Publication();

    @Embedded
    private SoftDeletion softDeletion = new SoftDeletion();

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public PageTemplate getTemplate() { return template; }
    public void setTemplate(PageTemplate template) { this.template = template; }

    public List<AquilaPageBlock> getBlocks() { return blocks; }
    public void setBlocks(List<AquilaPageBlock> blocks) { this.blocks = blocks; }

    public boolean isHomePage() { return homePage; }
    public void setHomePage(boolean homePage) { this.homePage = homePage; }

    @Override
    public Publication getPublication() { return publication; }

    @Override
    public SoftDeletion getSoftDeletion() { return softDeletion; }
}
