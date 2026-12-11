package com.semiheren.lorecaravan.engagement.internal.dto;

import com.semiheren.lorecaravan.engagement.TargetType;

/** Where a comment lives: used to re-render the comment section or redirect after a change. */
public record CommentRef(TargetType type, long targetId, String targetUrl) {
}
