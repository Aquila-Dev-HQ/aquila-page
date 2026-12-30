package com.example.pageapp.mailing;

import dev.aquilacms.cms.content.CmsField;
import dev.aquilacms.page.block.AquilaPageBlock;
import dev.aquilacms.page.block.FormTab;

public class SignUpBlock extends AquilaPageBlock {

    @CmsField
    private String heading;

    @CmsField
    @FormTab("Sending")
    private String sender;

    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }

    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }
}
