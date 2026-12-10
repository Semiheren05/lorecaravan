package com.semiheren.lorecaravan.catalog;

import java.time.LocalDate;

/** A game patch (version label and release date). */
public record PatchSummary(long id, String version, LocalDate releasedAt) {
}
