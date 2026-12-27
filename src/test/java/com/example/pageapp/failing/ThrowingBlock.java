package com.example.pageapp.failing;

import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.BlockContext;

/** Fails while its data is loaded. */
public class ThrowingBlock extends AquilaPageBlock {

    @Override
    protected void prepare(BlockContext context) {
        throw new IllegalStateException("the block's prepare went wrong");
    }
}
