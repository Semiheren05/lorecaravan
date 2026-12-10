package com.semiheren.lorecaravan.catalog.internal.dto;

import java.time.LocalDate;

public record PatchResponse(Long id, String version, String title, LocalDate releasedAt) {
}
