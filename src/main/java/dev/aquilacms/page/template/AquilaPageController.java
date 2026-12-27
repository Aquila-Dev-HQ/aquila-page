package dev.aquilacms.page.template;

import dev.aquilacms.page.AbstractPage;
import dev.aquilacms.page.ClassNames;
import java.util.Locale;
import org.springframework.ui.Model;
import org.springframework.util.ClassUtils;

/**
 * A template's optional logic: a class of the site that puts data into the model of the pages drawn with a template.
 * The content manager picks it from a dropdown on the template.
 *
 * <p>Make it a Spring bean, for which {@code @Component} is enough: Spring's component scan finds such a class in the
 * site's packages. Spring calls its constructor with whatever it asks for, such as a repository:
 *
 * <pre>{@code
 * @Component
 * public class BlogFooterData extends AquilaPageController {
 *     private final BlogPostRepository posts;
 *     public BlogFooterData(BlogPostRepository posts) { this.posts = posts; }
 *
 *     @Override
 *     public void prepare(AbstractPage page, Model model) {
 *         model.addAttribute("latestPosts", posts.findLatest(3));
 *     }
 * }
 * }</pre>
 *
 * <p>A template stores the class name in small letters with hyphens ({@code blog-footer-data}), so renaming the class
 * leaves templates that chose it without their data until it is chosen again. It has to be a named class, not an
 * anonymous one.
 *
 * <p>No two controllers can share a class name, even in different packages: Spring names a {@code @Component} bean
 * after its class, so its own duplicate-bean error stops the start before this module can say what to do. Rename one
 * of the classes.
 */
public abstract class AquilaPageController {

    /** The label in the dropdown. Unless overridden, the class name in words: "Blog Footer Data". */
    public String name() {
        return classNameSplitBy(" ");
    }

    /**
     * Puts the data into {@code model}, the named values the view can read, before a page is drawn.
     */
    public abstract void prepare(AbstractPage page, Model model);

    /** What a template stores: {@code blog-footer-data} for {@code BlogFooterData}. */
    String key() {
        return classNameSplitBy("-").toLowerCase(Locale.ROOT);
    }

    // getUserClass: the class the site wrote, not the subclass Spring generates around it for things like
    // @Transactional.
    private String classNameSplitBy(String separator) {
        return ClassNames.splitWords(ClassUtils.getUserClass(this).getSimpleName(), separator);
    }
}
