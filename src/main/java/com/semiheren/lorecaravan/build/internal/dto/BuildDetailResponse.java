package com.semiheren.lorecaravan.build.internal.dto;

import java.time.Instant;
import java.util.List;

import com.semiheren.lorecaravan.engagement.EngagementState;

/**
 * Everything of the build detail page. {@code descriptionHtml} is sanitized Markdown output (safe for
 * {@code th:utext}).
 */
public record BuildDetailResponse(long id, String title, String slug, String url, GameHeader game, String className,
        String playstyle, String patchVersion, boolean oldPatch, boolean outdated, String summary,
        List<EquipmentLine> equipment, List<SkillLine> skills, List<StatLine> stats, String descriptionHtml,
        String authorName, Instant createdAt, Instant updatedAt, boolean canEdit, boolean canDelete,
        boolean canMarkOutdated, boolean canVote, EngagementState engage, String metaDescription) {
}
