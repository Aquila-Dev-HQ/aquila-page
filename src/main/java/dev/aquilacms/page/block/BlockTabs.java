package dev.aquilacms.page.block;

import dev.aquilacms.cms.records.CmsRecordRegistry;
import dev.aquilacms.cms.records.RecordDescriptor;
import dev.aquilacms.cms.types.CmsFieldDescriptor;
import dev.aquilacms.cms.types.CmsTypeDescriptor;
import dev.aquilacms.cms.types.CmsTypeRegistry;
import dev.aquilacms.core.AquilaStartupException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;

/**
 * The tabs of every block's dialog, from the {@link FormTab} annotations on its fields. They are read while the site
 * starts, as {@link BlockViews} checks the views, so that a mistake stops the start.
 */
public class BlockTabs implements SmartInitializingSingleton {

    /** The tab of a field that names none. */
    public static final String CONTENT = "Content";

    // The fields every block has, which the dialog does not show.
    private static final Set<String> HIDDEN = Set.of("slot", "source");

    /**
     * One tab.
     *
     * @param name  as the block's fields spell it
     * @param label what the admin shows
     * @param keys  the names of the fields on the tab, in the dialog's order
     */
    public record Tab(String name, String label, List<String> keys) {}

    private final CmsTypeRegistry types;
    private final CmsRecordRegistry records;
    private final MessageSource messages;

    // By the block's stored name, then by tab name. Filled once at startup and only read afterwards.
    private final Map<String, Map<String, List<String>>> tabs = new LinkedHashMap<>();

    // The last parameter's name matters: a site may have several message sources, for its mails for example, and Spring
    // then takes the bean called like the parameter. "messageSource" is the one that reads the site's messages file.
    public BlockTabs(CmsTypeRegistry types, CmsRecordRegistry records, MessageSource messageSource) {
        this.types = types;
        this.records = records;
        this.messages = messageSource;
    }

    @Override
    public void afterSingletonsInstantiated() {
        // Every block that some item, such as a page, can hold.
        for (CmsTypeDescriptor type : types.all()) {
            for (RecordDescriptor record : records.reachableFrom(type)) {
                if (AquilaPageBlock.class.isAssignableFrom(record.recordClass())) {
                    Map<String, List<String>> found = tabsOf(record);
                    // One tab is no tabs: the dialog shows such a block as a plain list of fields.
                    if (found.size() > 1) {
                        tabs.put(record.name(), found);
                    }
                }
            }
        }
    }

    /**
     * The tabs of each block that has more than one, by the block's stored name. The labels are looked up at each call,
     * because they depend on the language of the request.
     */
    public Map<String, List<Tab>> all() {
        Map<String, List<Tab>> all = new LinkedHashMap<>();
        tabs.forEach((block, byName) -> all.put(block, byName.entrySet().stream()
                .map(tab -> new Tab(tab.getKey(), label(tab.getKey()), tab.getValue()))
                .toList()));
        return all;
    }

    /** Tab name to field names: {@code Content} first if it has a field, then the others by their first field. */
    private static Map<String, List<String>> tabsOf(RecordDescriptor record) {
        // The key is the name in lower case, so that two spellings of a name are one tab.
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, List<String>> keys = new LinkedHashMap<>();
        for (CmsFieldDescriptor field : record.fields()) {
            if (!HIDDEN.contains(field.name())) {
                String name = tabNameOf(field);
                String same = name.toLowerCase(Locale.ROOT);
                names.putIfAbsent(same, name);
                keys.computeIfAbsent(same, k -> new ArrayList<>()).add(field.name());
            }
        }

        Map<String, List<String>> ordered = new LinkedHashMap<>();
        String content = CONTENT.toLowerCase(Locale.ROOT);
        if (keys.containsKey(content)) {
            ordered.put(names.get(content), List.copyOf(keys.get(content)));
        }
        // Putting a name that is already there leaves it in its place, so Content stays first.
        keys.forEach((same, fields) -> ordered.put(names.get(same), List.copyOf(fields)));
        return ordered;
    }

    private static String tabNameOf(CmsFieldDescriptor field) {
        // The Java field itself, which for an inherited field is declared in a superclass of the block.
        FormTab tab = field.field().getAnnotation(FormTab.class);
        if (tab == null) {
            return CONTENT;
        }
        if (tab.value().isBlank()) {
            throw new AquilaStartupException("Field " + field.field().getDeclaringClass().getName() + "."
                    + field.name() + " has @FormTab with no name; give the tab a name or remove the annotation");
        }
        return tab.value().strip();
    }

    /** As the CMS finds its labels: the site's messages file, else the name itself. */
    private String label(String name) {
        // With null as the default, a missing key gives null instead of an exception.
        String fromFile = messages.getMessage("FormTab." + name, null, null, LocaleContextHolder.getLocale());
        return fromFile == null || fromFile.isBlank() ? name : fromFile;
    }
}
