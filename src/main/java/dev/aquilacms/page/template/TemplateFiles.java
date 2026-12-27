package dev.aquilacms.page.template;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.aquilacms.page.ViewFiles;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.util.ResourceUtils;
import org.springframework.util.StringUtils;

/**
 * The template files a site has for its pages, those under {@code templates/pages/}, and the slots each one draws.
 * The folder can be spread over the site and the jars of its modules, and the files of all of them are listed.
 *
 * <p>The files are read anew on every call, so a slot added to a file while the site runs from a folder shows up in
 * the admin without a restart.
 */
public class TemplateFiles {

    /**
     * One file: its Thymeleaf view name ({@code pages/nested/inner}) and the names of the slot tags written in it, in
     * order. Tags in fragments the file includes are not among them.
     */
    // @JsonProperty fixes the names, so a site's global Jackson naming strategy can't change what the admin reads.
    public record TemplateFile(@JsonProperty("view") String view, @JsonProperty("slots") List<String> slots) {}

    private static final String FOLDER = "pages/";

    // Thymeleaf's "prototype-only" comment: a comment to a browser opening the file, but Thymeleaf takes the two markers
    // away and draws what is between them.
    private static final Pattern PROTOTYPE_ONLY = Pattern.compile("<!--/\\*/(.*?)/\\*/-->", Pattern.DOTALL);

    // Thymeleaf's parser-level comment, which never reaches the visitor. It is removed here with all it holds, ordinary
    // comments included.
    private static final Pattern PARSER_COMMENT = Pattern.compile("<!--/\\*.*?\\*/-->", Pattern.DOTALL);

    // An ordinary HTML comment: a tag inside one is not listed.
    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

    // A name of any other shape, such as ${x}, could never match a slot's key.
    private static final Pattern SLOT_KEY = Pattern.compile(TemplateSlot.KEY);

    // One attribute: its name, then perhaps = and a value in double quotes, single quotes or none.
    private static final Pattern ATTRIBUTE =
            Pattern.compile("([^\\s\"'=<>/]+)(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`/]+)))?");

    // The opening of a slot tag, with all its attributes in group 1. Read attribute by attribute, so that a ">" inside
    // a quoted value doesn't end the tag. Thymeleaf's HTML mode doesn't mind the case of names, so neither do we.
    private static final Pattern SLOT_TAG = Pattern.compile(
            "<aquila:slot((?:\\s+" + ATTRIBUTE.pattern() + ")*+)\\s*/?>", Pattern.CASE_INSENSITIVE);

    private final ViewFiles views;
    private final String prefix;
    private final String suffix;
    private final Charset encoding;
    private final ResourcePatternResolver resources;

    public TemplateFiles(Environment environment, ResourceLoader resources) {
        // Thymeleaf's own settings, so that the files listed are the ones it would draw.
        this.views = new ViewFiles(environment, resources);
        // "classpath:" means the first match on the classpath; "classpath*:" means every one, which listing needs.
        this.prefix = views.prefix().startsWith("classpath:")
                ? "classpath*:" + views.prefix().substring("classpath:".length()) : views.prefix();
        this.suffix = views.suffix();
        this.encoding = environment.getProperty("spring.thymeleaf.encoding", Charset.class, StandardCharsets.UTF_8);
        // Spring's file finder, which understands patterns such as **/*.html both in folders and inside jars (a
        // java.io.File can't see into a jar).
        this.resources = new PathMatchingResourcePatternResolver(resources);
    }

    /** Every template file, ordered by view name. */
    public List<TemplateFile> all() {
        Map<String, TemplateFile> byView = new TreeMap<>();
        try {
            // The pages folder of each classpath entry that has one, in classpath order.
            for (Resource folder : resources.getResources(prefix + FOLDER)) {
                if (!folder.exists()) {
                    continue;
                }
                for (Resource file : resources.getResources(folder.getURL() + "**/*" + suffix)) {
                    String path = pathBelow(folder, file);
                    String view = FOLDER + path.substring(0, path.length() - suffix.length());
                    // The first one on the classpath wins, as it does when Thymeleaf loads the view.
                    if (!byView.containsKey(view)) {
                        byView.put(view, new TemplateFile(view, slotsIn(file.getContentAsString(encoding))));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the page templates in " + prefix + FOLDER, e);
        }
        return new ArrayList<>(byView.values());
    }

    // Where the file is inside the folder, with "/" between the parts: nested/inner.html.
    private static String pathBelow(Resource folder, Resource file) throws IOException {
        if (ResourceUtils.isFileURL(folder.getURL())) {
            // On disk the two are compared as paths, not as URLs: the folder of a relative "file:" prefix stays
            // relative while its files come back absolute, and a URL may write an accented letter in either of two ways.
            Path below = absolute(folder).relativize(absolute(file));
            return below.toString().replace(File.separatorChar, '/');
        }
        // In a jar there is only the URL. Both are decoded (%20 is a space) before the one is cut off the other.
        return decodedPath(file).substring(decodedPath(folder).length());
    }

    private static Path absolute(Resource resource) throws IOException {
        return resource.getFile().toPath().toAbsolutePath().normalize();
    }

    private static String decodedPath(Resource resource) throws IOException {
        return StringUtils.uriDecode(resource.getURL().getPath(), StandardCharsets.UTF_8);
    }

    /** The file of this view name; empty for no name, or one that is not (or no longer) a page template. */
    public Optional<TemplateFile> find(String view) {
        return all().stream().filter(file -> file.view().equals(view)).findFirst();
    }

    /**
     * Whether {@link #find} would find the file. It looks at that one address and reads nothing, so it is cheap enough
     * for every page request, which {@code all()} and {@code find} are not.
     */
    public boolean exists(String view) {
        // cleanPath works out any "..", which could lead out of the folder.
        return view != null && view.startsWith(FOLDER) && StringUtils.cleanPath(view).equals(view)
                && views.exists(view);
    }

    /**
     * The slot a tag's {@code name} means: the value without spaces around it, if it could be a slot's key. The admin's
     * list of slots and the tag itself both ask this, so they agree on which slots a file has.
     */
    public static Optional<String> slotName(String attributeValue) {
        return Optional.ofNullable(attributeValue).map(String::trim)
                .filter(name -> SLOT_KEY.matcher(name).matches());
    }

    /**
     * The {@code name}s of the {@code <aquila:slot>} tags in a template's text, each once, in order. Only names that
     * could be a slot's key (small letters, digits and hyphens) are listed.
     */
    static List<String> slotsIn(String html) {
        Set<String> slots = new LinkedHashSet<>();
        // In this order: a prototype-only marker also looks like the start of the other two kinds of comment.
        String drawn = PROTOTYPE_ONLY.matcher(html).replaceAll("$1");
        drawn = PARSER_COMMENT.matcher(drawn).replaceAll("");
        drawn = COMMENT.matcher(drawn).replaceAll("");
        Matcher tag = SLOT_TAG.matcher(drawn);
        while (tag.find()) {
            Matcher attribute = ATTRIBUTE.matcher(tag.group(1));
            while (attribute.find()) {
                if (attribute.group(1).equalsIgnoreCase("name")) {
                    // Whichever of the three ways of writing a value was used.
                    for (int i = 2; i <= 4; i++) {
                        slotName(attribute.group(i)).ifPresent(slots::add);
                    }
                }
            }
        }
        return List.copyOf(slots);
    }
}
