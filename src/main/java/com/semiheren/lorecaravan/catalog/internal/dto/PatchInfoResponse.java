package com.semiheren.lorecaravan.catalog.internal.dto;

import java.time.LocalDate;

public record PatchInfoResponse(String version, LocalDate releasedAt) {
}
