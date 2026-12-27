package com.example.pageapp.failing;

import dev.aquilacms.page.block.AquilaPageBlock;

/** Its view has a slot tag for the very slot the block is in, so drawing it would never end. */
public class NestingBlock extends AquilaPageBlock {}
