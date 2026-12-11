package com.semiheren.lorecaravan.wiki.internal.dto;

public record DiffResponse(WikiGameHeader game, String pageSlug, String pageTitle, RevisionInfo from,
        RevisionInfo to, DiffResult diff) {
}
