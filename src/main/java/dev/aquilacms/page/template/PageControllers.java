package dev.aquilacms.page.template;

import dev.aquilacms.core.AquilaStartupException;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.util.ClassUtils;

/**
 * Every page controller the site has, by the name a template stores. Spring passes the constructor the list of all
 * beans of the type. Two under one stored name stop the start, and so does one that has no name to store.
 */
public class PageControllers {

    private final Map<String, AquilaPageController> byKey = new LinkedHashMap<>();

    public PageControllers(List<AquilaPageController> controllers) {
        // Sorted by class name, so that the error for a shared name reads the same on every start.
        for (AquilaPageController c : controllers.stream().sorted(Comparator.comparing(PageControllers::className))
                .toList()) {
            // An anonymous class (new AquilaPageController() { ... }) has an empty class name.
            if (ClassUtils.getUserClass(c).isAnonymousClass()) {
                throw new AquilaStartupException("Page controller " + className(c)
                        + " is an anonymous class, so it has no name to store. Make it a named class");
            }
            AquilaPageController other = byKey.put(c.key(), c);
            if (other != null) {
                // The same class twice, such as a @Component that a @Bean method also returns: nothing to rename.
                if (className(other).equals(className(c))) {
                    throw new AquilaStartupException("The page controller " + className(c)
                            + " is registered as two beans. Remove one of them");
                }
                throw new AquilaStartupException("Two page controllers have the stored name \"" + c.key() + "\": "
                        + className(other) + " and " + className(c) + ". Rename one of the classes");
            }
        }
    }

    /** The controller a template names; empty if it names none, or one the site no longer has. */
    public Optional<AquilaPageController> find(String key) {
        return Optional.ofNullable(byKey.get(key));
    }

    /** Every controller, in no particular order. */
    Collection<AquilaPageController> all() {
        return Collections.unmodifiableCollection(byKey.values());
    }

    private static String className(AquilaPageController c) {
        return ClassUtils.getUserClass(c).getName();
    }
}
