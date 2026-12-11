package com.semiheren.lorecaravan.wiki.internal.dto;

import java.util.List;

/** Line based comparison; {@code tooLarge} is true when the texts are too long to compare (rows are empty). */
public record DiffResult(List<DiffRow> rows, boolean tooLarge, boolean identical) {
}
