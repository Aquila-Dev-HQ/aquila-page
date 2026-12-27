package dev.aquilacms.page;

/**
 * How the module turns a class's name into words, so that the names it makes from classes (a block's view file, a page
 * controller's stored name and label) all split them alike.
 */
public final class ClassNames {

    private ClassNames() {}

    /**
     * {@code BlogFooterData} with {@code "-"} is {@code Blog-Footer-Data}. A word starts at a capital that follows a
     * small letter or digit, as in the name the CMS stores for a block.
     */
    public static String splitWords(String simpleName, String separator) {
        // The two lookarounds match the empty spot between two letters, so nothing is replaced, only put in.
        return simpleName.replaceAll("(?<=[a-z0-9])(?=[A-Z])", separator);
    }
}
