package com.semiheren.lorecaravan.catalog.internal.dto;

import java.time.LocalDate;
import java.util.List;

public record GamePageResponse(Long id, String slug, String name, String summary, List<String> paragraphs,
        String coverUrl, List<LabelResponse> genres, List<LabelResponse> platforms, List<LabelResponse> tags,
        LocalDate releaseDate, String developerName, String publisherName, boolean mmorpg, boolean draft,
        PatchInfoResponse currentPatch, FollowStateResponse follow, String metaDescription) {
}
