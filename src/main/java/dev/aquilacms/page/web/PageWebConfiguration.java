package dev.aquilacms.page.web;

import dev.aquilacms.page.block.BlockViewResolver;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.format.support.FormattingConversionService;
import org.springframework.web.servlet.ViewResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.handler.ConversionServiceExposingInterceptor;
import org.springframework.web.servlet.resource.ResourceUrlProvider;
import org.springframework.web.servlet.resource.ResourceUrlProviderExposingInterceptor;

/**
 * Adds the page URLs to Spring MVC, and the slot tag and the module's block views to Thymeleaf. Any
 * {@code HandlerMapping} bean joins the ones Spring MVC already has; its order says where.
 */
@Configuration(proxyBeanMethods = false)
public class PageWebConfiguration {

    // Boot gives the Thymeleaf engine every dialect and every template resolver it finds among the beans.
    @Bean
    AquilaDialect aquilaPageDialect() {
        return new AquilaDialect();
    }

    @Bean
    BlockViewResolver aquilaPageBlockViewResolver(@Value("${spring.thymeleaf.cache:true}") boolean cache) {
        return new BlockViewResolver(cache);
    }

    @Bean
    PageHandlerMapping aquilaPageHandlerMapping(PageUrls urls, PageRenderer renderer,
            ObjectProvider<WebMvcConfigurer> site,
            @Qualifier("mvcConversionService") FormattingConversionService conversion,
            @Qualifier("mvcResourceUrlProvider") ResourceUrlProvider resourceUrls,
            List<ViewResolver> viewResolvers) {
        var mapping = new PageHandlerMapping(urls, renderer);
        mapping.setInterceptors(new Interceptors(site, conversion, resourceUrls, viewResolvers).all());
        return mapping;
    }

    @Bean
    HomePageHandlerMapping aquilaPageHomeHandlerMapping(PageUrls urls, PageRenderer renderer,
            ObjectProvider<WebMvcConfigurer> site,
            @Qualifier("mvcConversionService") FormattingConversionService conversion,
            @Qualifier("mvcResourceUrlProvider") ResourceUrlProvider resourceUrls,
            List<ViewResolver> viewResolvers) {
        var mapping = new HomePageHandlerMapping(urls, renderer);
        mapping.setInterceptors(new Interceptors(site, conversion, resourceUrls, viewResolvers).all());
        return mapping;
    }

    /**
     * The interceptors for page requests: code that runs before and after a request is handled. Spring MVC gives the
     * site's interceptors only to the mappings it creates itself, so ours has to collect them the same way; otherwise
     * the site's language switch, say, would work everywhere but on pages. The two after them are Spring's own: they
     * let a view use the site's formatters and versioned URLs for static files.
     */
    private static final class Interceptors extends InterceptorRegistry {

        Interceptors(ObjectProvider<WebMvcConfigurer> site, FormattingConversionService conversion,
                ResourceUrlProvider resourceUrls, List<ViewResolver> viewResolvers) {
            // First in, so its postHandle runs last (they run in reverse): the site's still see the view's name.
            addInterceptor(new PageRenderer.Drawing(viewResolvers)).order(Ordered.HIGHEST_PRECEDENCE);
            site.orderedStream().forEach(configurer -> configurer.addInterceptors(this));
            addInterceptor(new ConversionServiceExposingInterceptor(conversion));
            addInterceptor(new ResourceUrlProviderExposingInterceptor(resourceUrls));
        }

        // A subclass, because Spring made getInterceptors() protected.
        Object[] all() {
            return getInterceptors().toArray();
        }
    }
}
