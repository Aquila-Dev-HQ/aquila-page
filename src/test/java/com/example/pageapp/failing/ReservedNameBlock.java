package com.example.pageapp.failing;

import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.BlockContext;

/** Gives its view a variable under a name the module uses itself. */
public class ReservedNameBlock extends AquilaPageBlock {

    @Override
    protected void prepare(BlockContext context) {
        context.put("block", "something else");
    }
}
