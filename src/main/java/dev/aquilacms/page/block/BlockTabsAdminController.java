package dev.aquilacms.page.block;

import dev.aquilacms.page.block.BlockTabs.Tab;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tells the admin which tabs each block's dialog has. It needs a logged-in admin without saying so here: the CMS's
 * security chain covers every URL under /cms.
 */
@RestController
@RequestMapping("/cms/api/admin/page/block-tabs")
public class BlockTabsAdminController {

    private final BlockTabs tabs;

    public BlockTabsAdminController(BlockTabs tabs) {
        this.tabs = tabs;
    }

    @GetMapping
    public Map<String, List<Tab>> all() {
        return tabs.all();
    }
}
