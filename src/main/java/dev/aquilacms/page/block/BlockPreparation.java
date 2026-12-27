package dev.aquilacms.page.block;

import dev.aquilacms.page.AbstractPage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.BeanFactory;

/**
 * Runs a block's {@link AquilaPageBlock#prepare}. It is in this package because {@code prepare} is {@code protected}:
 * only the module calls it, and a site's blocks can override it without making it public.
 */
public final class BlockPreparation {

    /** What every block's view gets from the module, so a block can't use these names for data of its own. */
    private static final Set<String> RESERVED = Set.of("block", "page", "pageUrls");

    private BlockPreparation() {}

    /**
     * Must run in the transaction the page was loaded in.
     *
     * @param beans Spring's container, which holds every bean and which the block's {@code context.bean(...)} asks
     * @return what the block put aside for its view, by name
     */
    public static Map<String, Object> prepare(AquilaPageBlock block, AbstractPage page, BeanFactory beans) {
        Map<String, Object> variables = new LinkedHashMap<>();
        block.prepare(new BlockContext() {
            @Override
            public AbstractPage page() {
                return page;
            }

            @Override
            public void put(String name, Object value) {
                if (RESERVED.contains(name)) {
                    throw new IllegalArgumentException("\"" + name + "\" is a name the module uses itself in the view of "
                            + block.getClass().getName() + "; choose another");
                }
                variables.put(name, value);
            }

            @Override
            public <T> T bean(Class<T> type) {
                return beans.getBean(type);
            }
        });
        return variables;
    }
}
