package dev.aquilacms.page.web;

import dev.aquilacms.cms.content.PublicationStatus;
import dev.aquilacms.cms.items.ItemPublished;
import dev.aquilacms.cms.items.RevisionService;
import dev.aquilacms.core.EntityRegistry;
import dev.aquilacms.page.AbstractPage;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.context.event.EventListener;

/**
 * Keeps "Home page?" ticked on one page only: when a ticked page goes live, the page that was the home page until
 * then loses the tick. A tick on a draft, or in a pending edit, moves nothing and is left waiting: the page that is
 * published last wins.
 */
public class HomePageKeeper {

    private final EntityManager em;
    private final EntityRegistry entities;
    private final RevisionService revisions;

    public HomePageKeeper(EntityManager em, EntityRegistry entities, RevisionService revisions) {
        this.em = em;
        this.entities = entities;
        this.revisions = revisions;
    }

    /**
     * {@code @EventListener}: Spring calls this for every {@link ItemPublished} event. It runs inside the publish's
     * transaction, so the tick moves together with the publish or not at all.
     */
    @EventListener
    public void untickThePreviousHomePage(ItemPublished event) {
        // A page can be published while it is in the trash. Nobody can visit it, so it isn't the home page.
        if (!(event.entity() instanceof AbstractPage home) || !home.isHomePage() || home.isTrashed()) {
            return;
        }
        // The class, and so the name to query by, is only known at runtime: a site may replace DefaultPage.
        String pages = em.getMetamodel().entity(entities.activeClass(AbstractPage.class)).getName();
        // Normally one page or none; none when the home page itself is published again. The trash is searched too: a
        // page that kept its tick there would take the home page back when restored.
        List<AbstractPage> previous = em.createQuery("select p from " + pages + " p where p.homePage = true"
                        + " and p.publication.status = :published and p.id <> :home", AbstractPage.class)
                .setParameter("published", PublicationStatus.PUBLISHED)
                .setParameter("home", home.getId())
                .getResultList();
        if (previous.isEmpty()) {
            return;
        }
        List<Long> ids = previous.stream().map(AbstractPage::getId).toList();
        // An UPDATE statement (a JPQL bulk update) rather than setHomePage(false): changing the entity would make
        // Hibernate validate the whole old page at commit, and one with, say, a blank title from before titles were
        // required would stop the new home page from being published. The statement bypasses the entity, hence
        // updatedAt by hand and the refresh, which re-reads the row.
        em.createQuery("update " + pages + " p set p.homePage = false, p.updatedAt = :now where p.id in :ids")
                .setParameter("now", Instant.now().truncatedTo(ChronoUnit.MICROS))
                .setParameter("ids", ids)
                .executeUpdate();
        previous.forEach(em::refresh);
        // In its unpublished edit as well, or publishing that later would take the home page back. After the refresh,
        // because the edit is compared with the live page.
        revisions.setInPending(event.type(), "homePage", false, ids);
    }
}
