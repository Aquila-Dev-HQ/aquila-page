package com.example.pageapp.blocks;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.MediaRef;
import dev.aquilacms.page.block.AquilaPageBlock;
import java.util.ArrayList;
import java.util.List;

/** Its name is two words, so its view is {@code image-gallery.html}. */
public class ImageGalleryBlock extends AquilaPageBlock {

    @CmsField
    private List<MediaRef> images = new ArrayList<>();

    public List<MediaRef> getImages() { return images; }
    public void setImages(List<MediaRef> images) { this.images = images; }
}
