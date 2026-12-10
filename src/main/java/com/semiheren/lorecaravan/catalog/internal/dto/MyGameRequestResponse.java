package com.semiheren.lorecaravan.catalog.internal.dto;

import java.time.Instant;

import com.semiheren.lorecaravan.catalog.internal.entity.RequestStatus;

/** A member's own request; {@code gameSlug} is set once the request produced a published game. */
public record MyGameRequestResponse(Long id, String name, RequestStatus status, String reviewNote, Instant createdAt,
        String gameSlug) {
}
