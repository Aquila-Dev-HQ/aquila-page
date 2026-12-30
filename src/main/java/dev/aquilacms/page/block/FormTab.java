package dev.aquilacms.page.block;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Puts a field on a tab of the dialog or form it is edited in: {@code @FormTab("Style")} beside {@code @CmsField}.
 * Fields with the same name share a tab; capital letters and blanks around the name make no difference. A field without
 * it is on the tab {@code Content}, which comes first.
 *
 * <p>This module reads it on the fields of {@linkplain AquilaPageBlock blocks}, inherited ones included, for the dialog
 * in which a block is filled in. It does not read it on the fields of a record inside a block, such as one card of a
 * list. A block whose fields are all on one tab gets no bar of tabs, only the plain list of its fields.
 *
 * <p>The tab's label can be set in the site's messages file, as {@code FormTab.<name>}. The name there is spelled as
 * the first of the block's fields on that tab spells it, and capital letters count: if one block writes {@code Style}
 * and another {@code style}, the file needs an entry for each. A blank in the name is written with a backslash before
 * it in a properties file: {@code FormTab.Look\ and\ feel=Appearance}.
 */
@Target(ElementType.FIELD)
// RUNTIME: Java keeps the annotation in the running program, so that the module can read it at startup.
@Retention(RetentionPolicy.RUNTIME)
public @interface FormTab {

    String value();
}
