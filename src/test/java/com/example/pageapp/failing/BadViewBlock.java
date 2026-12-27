package com.example.pageapp.failing;

import dev.aquilacms.page.block.AquilaPageBlock;

/** Fails while its view is drawn, after far more text than the server buffers. */
public class BadViewBlock extends AquilaPageBlock {}
