package com.semiheren.lorecaravan.build.internal.dto;

import com.semiheren.lorecaravan.build.internal.entity.ContentStatus;

/** Minimal identity of a build or recipe (title, owner, status) for the engagement resolvers. */
public record ContentLink(Long id, Long gameId, String title, String slug, Long authorId, ContentStatus status) {
}
