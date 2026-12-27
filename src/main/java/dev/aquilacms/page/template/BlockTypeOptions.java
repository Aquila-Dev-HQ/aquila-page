package dev.aquilacms.page.template;

import dev.aquilacms.cms.content.CmsOptions;
import dev.aquilacms.cms.records.CmsRecordRegistry;
import dev.aquilacms.cms.types.CmsLabels;
import dev.aquilacms.page.block.AquilaPageBlock;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/** The block types a slot can allow: the stored name and label of each block class of the site, ordered by label. */
public class BlockTypeOptions implements CmsOptions {

    private final CmsRecordRegistry records;
    private final CmsLabels labels;

    public BlockTypeOptions(CmsRecordRegistry records, CmsLabels labels) {
        this.records = records;
        this.labels = labels;
    }

    @Override
    public Map<String, String> options() {
        Map<String, String> options = new LinkedHashMap<>();
        records.namesFor("The block types of a template", AquilaPageBlock.class).stream()
                .map(records::get)
                .sorted(Comparator.comparing(labels::recordLabel, String.CASE_INSENSITIVE_ORDER))
                .forEach(block -> options.put(block.name(), labels.recordLabel(block)));
        return options;
    }
}
