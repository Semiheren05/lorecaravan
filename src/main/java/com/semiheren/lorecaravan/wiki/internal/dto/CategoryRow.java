package com.semiheren.lorecaravan.wiki.internal.dto;

/** A category of a game with the number of published pages in it. */
public record CategoryRow(String slug, String name, long pageCount) {
}
