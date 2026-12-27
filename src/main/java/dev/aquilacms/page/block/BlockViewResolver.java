package dev.aquilacms.page.block;

import java.util.Map;
import java.util.Set;
import org.thymeleaf.IEngineConfiguration;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ITemplateResolver;
import org.thymeleaf.templateresolver.TemplateResolution;

/**
 * Finds a block's view in {@code classpath:/templates/blocks/} when the site's own settings don't lead to one: a site
 * that keeps its views elsewhere ({@code spring.thymeleaf.prefix}) would otherwise not see those in a module's jar.
 *
 * <p>A template resolver is what Thymeleaf asks for the file of a view name. There can be several, asked in order until
 * one answers. Merely being last would not do for this one: with {@code spring.thymeleaf.check-template=false} the
 * site's resolver answers for files that don't exist too. So it goes first, and leaves the view to the others if one of
 * them really has it.
 */
public class BlockViewResolver extends SpringResourceTemplateResolver {

    static final String PREFIX = "classpath:/templates/";
    static final String SUFFIX = ".html";

    /** @param cache whether Thymeleaf may keep a view once it is read, or must read it for every page */
    public BlockViewResolver(boolean cache) {
        setName("aquilaPageBlockViews");
        setOrder(Integer.MIN_VALUE);
        setResolvablePatterns(Set.of(BlockViews.FOLDER + "*"));
        setPrefix(PREFIX);
        setSuffix(SUFFIX);
        setTemplateMode(TemplateMode.HTML);
        setCharacterEncoding("UTF-8");
        setCacheable(cache);
        setCheckExistence(true);
    }

    @Override
    protected boolean computeResolvable(IEngineConfiguration configuration, String ownerTemplate, String template,
            Map<String, Object> attributes) {
        return super.computeResolvable(configuration, ownerTemplate, template, attributes)
                && configuration.getTemplateResolvers().stream().filter(other -> other != this)
                        .noneMatch(other -> has(other, configuration, ownerTemplate, template, attributes));
    }

    private static boolean has(ITemplateResolver resolver, IEngineConfiguration configuration, String ownerTemplate,
            String template, Map<String, Object> attributes) {
        TemplateResolution found = resolver.resolveTemplate(configuration, ownerTemplate, template, attributes);
        return found != null && (found.isTemplateResourceExistenceVerified() || found.getTemplateResource().exists());
    }
}
