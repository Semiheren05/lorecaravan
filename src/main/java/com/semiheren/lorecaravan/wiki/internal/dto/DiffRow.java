package com.semiheren.lorecaravan.wiki.internal.dto;

/**
 * A row of the diff table. Texts are plain text and must be rendered escaped. {@code skipped} is set for GAP rows
 * (unchanged lines that are not shown).
 */
public record DiffRow(Type type, Integer leftNo, String leftText, Integer rightNo, String rightText, int skipped) {

    public enum Type { SAME, ADD, DEL, CHANGE, GAP }

    /** CSS class of the table row. */
    public String cssClass() {
        return "diff-" + type.name().toLowerCase(java.util.Locale.ROOT);
    }
}
