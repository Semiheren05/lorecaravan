package com.semiheren.lorecaravan.account.internal.dto;

import java.time.Instant;

/** Public profile: never contains the e-mail address. */
public record PublicProfileResponse(String username, int reputation, Instant createdAt) {
}
