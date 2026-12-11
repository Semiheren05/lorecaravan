package com.semiheren.lorecaravan.wiki.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The reject form of the review page. */
public record RejectRevisionForm(
        @NotBlank(message = "{validation.required}")
        @Pattern(regexp = "COPIED_CONTENT|LOW_QUALITY|VANDALISM|OTHER", message = "{validation.wiki.reason.invalid}")
        String rejectReason,
        @Size(max = 500, message = "{validation.reviewnote.size}") String reviewNote) {
}
