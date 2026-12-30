package com.example.pageapp.tabs;

import dev.aquilacms.cms.content.CmsField;

public class InheritingBlock extends TabbedBase {

    @CmsField
    private String heading;

    public String getHeading() { return heading; }
    public void setHeading(String heading) { this.heading = heading; }
}
