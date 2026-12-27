package dev.aquilacms.page.web;

import dev.aquilacms.cms.content.LinkRef;
import dev.aquilacms.cms.content.PublicationStatus;
import dev.aquilacms.cms.controller.dto.LinkView;
import dev.aquilacms.cms.service.Slugs;
import dev.aquilacms.core.EntityRegistry;
import dev.aquilacms.page.AbstractPage;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Nulls;
import jakarta.persistence.criteria.Root;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import org.springframework.http.server.PathContainer;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * The one place that knows how a page and its URL belong together, in both directions; nothing else builds or parses
 * a page URL. Views have it as {@code pageUrls} and write {@code th:href="@{${pageUrls.of(page)}}"}. So when pages
 * get nested or special URLs, only this class changes.
 */
public class PageUrls {

    /** The home page's path. */
    static final String HOME = "/";

    // Spring's own route matching, the same as for a @GetMapping("/{slug}"), so page URLs treat trailing slashes,
    // letter case and %-escapes exactly as the site's other routes do: "/about/" and "/About" are not "/about".
    private static final PathPattern PAGE = PathPatternParser.defaultInstance.parse("/{slug}");

    // Everything under /cms is the CMS's. It has no route at exactly /cms, so without this a page could take that URL.
    private static final String CMS = "cms";

    private final EntityManager em;
    private final EntityRegistry entities;

    public PageUrls(EntityManager em, EntityRegistry entities) {
        this.em = em;
        this.entities = entities;
    }

    /**
     * The published page, not in the trash, that a path asks for: the home page for {@code /}, else the page with that
     * slug. The home page is found by its slug too, although {@link #of} gives {@code /} as its address.
     *
     * @param requestPath the path as it was requested (still %-encoded), without the application's context path
     */
    @Transactional(readOnly = true)
    public Optional<AbstractPage> find(String requestPath) {
        if (requestPath.equals(HOME)) {
            return home();
        }
        return slugIn(requestPath)
                .flatMap(slug -> visible((cb, page) -> cb.equal(page.get("publication").get("slug"), slug)));
    }

    /**
     * The home page: the published page, not in the trash, with "Home page?" ticked. {@link HomePageKeeper} normally
     * leaves one. There can be more when rows are changed outside the CMS, or a page was published while in the
     * trash and then restored; then it is the one with the latest {@code publishedAt}.
     */
    @Transactional(readOnly = true)
    public Optional<AbstractPage> home() {
        return visible((cb, page) -> cb.isTrue(page.get("homePage")));
    }

    /**
     * The page's path within the application, such as {@code /about}, or {@code /} for the home page. Only a ticked
     * page costs a query: a draft may be ticked without being the home page. Null for no page.
     */
    public String of(AbstractPage page) {
        if (page == null) {
            return null;
        }
        boolean isHome = page.isHomePage() && home().filter(home -> home.getId().equals(page.getId())).isPresent();
        return isHome ? HOME : "/" + page.getPublication().getSlug();
    }

    /**
     * The path of the page that a link leads to: {@code pageUrls.of(block.target)} in a block's view. Null when that
     * page is not published or in the trash, when the link is to something else than a page, and for no link at all.
     *
     * @param link a link as {@code block} has it, a {@link LinkRef}, or a page's id. An id alone doesn't say what it is
     *             the id of, so only give one that is a page's
     */
    public String of(Object link) {
        return switch (link) {
            case null -> null;
            case AbstractPage page -> of(page);
            case Number id -> of(id.longValue(), page -> true);
            case LinkRef<?> ref -> of(ref.id(), page -> true);
            // These also have the target's slug. A post with the same id as some page has another one, or none.
            case LinkView view -> of(view.id(), page -> hasSlug(page, view.slug()));
            case Map<?, ?> map when map.get("id") instanceof Number id ->
                    of(id.longValue(), page -> !map.containsKey("slug") || hasSlug(page, map.get("slug")));
            default -> throw new IllegalArgumentException(
                    "pageUrls.of needs a page, a link to one or its id, not " + link);
        };
    }

    private String of(long id, Predicate<AbstractPage> isTheTarget) {
        return visible((cb, page) -> cb.equal(page.get("id"), id)).filter(isTheTarget).map(this::of).orElse(null);
    }

    private static boolean hasSlug(AbstractPage page, Object slug) {
        return page.getPublication().getSlug().equals(slug);
    }

    /**
     * The slug a path asks for. Empty for anything the CMS wouldn't accept as a slug, and for {@code /cms}. Static, so
     * {@link PageHandlerMapping} can ask it without starting a transaction: {@code /favicon.ico} and the like never
     * reach the database.
     */
    static Optional<String> slugIn(String requestPath) {
        PathPattern.PathMatchInfo match = PAGE.matchAndExtract(PathContainer.parsePath(requestPath));
        return Optional.ofNullable(match)
                .map(m -> m.getUriVariables().get("slug"))
                .filter(slug -> Slugs.isValid(slug) && !slug.equals(CMS));
    }

    // The class is only known at runtime (a site may replace DefaultPage), hence the Criteria API, JPA's query builder.
    private Optional<AbstractPage> visible(
            BiFunction<CriteriaBuilder, Root<? extends AbstractPage>, jakarta.persistence.criteria.Predicate> condition) {
        Class<? extends AbstractPage> type =
                entities.activeClass(AbstractPage.class).asSubclass(AbstractPage.class);
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<AbstractPage> q = cb.createQuery(AbstractPage.class);
        Root<? extends AbstractPage> page = q.from(type);
        q.select(page).where(
                condition.apply(cb, page),
                cb.equal(page.get("publication").get("status"), PublicationStatus.PUBLISHED),
                cb.isNull(page.get("softDeletion").get("deletedAt")));
        // Nulls.LAST, because databases disagree on where a missing date sorts.
        q.orderBy(cb.desc(page.get("publication").get("publishedAt"), Nulls.LAST), cb.desc(page.get("id")));
        // A list, not a stream: of() is called from views, after the transaction, where a stream would be closed
        // before it is read.
        return em.createQuery(q).setMaxResults(1).getResultList().stream().findFirst();
    }
}
