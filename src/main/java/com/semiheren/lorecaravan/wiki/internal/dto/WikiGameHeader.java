package com.semiheren.lorecaravan.wiki.internal.dto;

/** The game a wiki page belongs to. */
public record WikiGameHeader(long id, String slug, String name, boolean mmorpg) {
}
