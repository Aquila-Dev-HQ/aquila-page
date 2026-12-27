package com.example.pageapp.blocks;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.cms.content.MediaRef;
import dev.aquilacms.page.block.AquilaPageBlock;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class HeroBlock extends AquilaPageBlock {

    @CmsField
    @NotBlank
    @Size(max = 120)
    private String heading;

    @CmsField
    private MediaRef image;

    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }

    public MediaRef getImage() { return image; }
    public void setImage(MediaRef image) { this.image = image; }
}
