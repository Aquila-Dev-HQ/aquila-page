package dev.aquilacms.page.block;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Puts a block's field on a tab of the block's dialog: {@code @FormTab("Style")} beside {@code @CmsField}. Fields with
 * the same name share a tab; capital letters and blanks around the name make no difference. A field without it is on
 * the tab {@code Content}, which comes first. A block with only one tab is shown as before, as a plain list of fields.
 *
 * <p>The tab's label can be set in the site's messages file, as {@code FormTab.<name>}.
 */
@Target(ElementType.FIELD)
// RUNTIME: Java keeps the annotation in the running program, so that the module can read it at startup.
@Retention(RetentionPolicy.RUNTIME)
public @interface FormTab {

    String value();
}
