package com.semiheren.lorecaravan.account.internal.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Used by the resend-verification and forgot-password forms. */
public record EmailRequest(
        @NotBlank(message = "{validation.required}")
        @Size(max = 254, message = "{validation.email.size}")
        @Email(message = "{validation.email.invalid}")
        String email) {
}
