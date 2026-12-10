package com.semiheren.lorecaravan.shared.error;

import java.time.Instant;

/** Standard JSON error body. */
public record ErrorResponse(Instant timestamp, int status, String message) {
}
