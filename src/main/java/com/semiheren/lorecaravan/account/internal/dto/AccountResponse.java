package com.semiheren.lorecaravan.account.internal.dto;

import java.time.Instant;
import java.util.List;

/** Private account view for the signed-in user. */
public record AccountResponse(String username, String email, List<String> roles, int reputation,
        boolean emailVerified, Instant createdAt) {
}
