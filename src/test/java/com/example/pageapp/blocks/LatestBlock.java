package com.example.pageapp.blocks;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.PublicationStatus;
import dev.aquilacms.page.DefaultPage;
import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.BlockContext;
import jakarta.persistence.EntityManager;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.hibernate.Hibernate;

/** A block that loads its own data: the newest pages, each with its template, which is a lazy relation. */
public class LatestBlock extends AquilaPageBlock {

    @CmsField
    @Min(1)
    @Max(12)
    private int count = 3;

    @Override
    protected void prepare(BlockContext context) {
        List<DefaultPage> pages = context.bean(EntityManager.class)
                .createQuery("select p from " + DefaultPage.class.getName() + " p where p.publication.status = :status"
                        + " and p.id <> :self order by p.id desc", DefaultPage.class)
                .setParameter("status", PublicationStatus.PUBLISHED)
                .setParameter("self", context.page().getId())
                .setMaxResults(count)
                .getResultList();
        // The view is drawn after the transaction, when nothing more can be loaded.
        pages.forEach(page -> Hibernate.initialize(page.getTemplate()));
        context.put("latest", pages);
    }

    public int getCount() { return count; }
    public void setCount(int count) { this.count = count; }
}
