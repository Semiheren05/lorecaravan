package com.semiheren.lorecaravan.catalog.internal.dto;

import jakarta.validation.constraints.Size;

public record RejectForm(@Size(max = 500, message = "{validation.reviewnote.size}") String reviewNote) {
}
