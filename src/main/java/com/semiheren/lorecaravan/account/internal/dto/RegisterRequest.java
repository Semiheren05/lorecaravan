package com.semiheren.lorecaravan.account.internal.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.semiheren.lorecaravan.account.internal.validation.PasswordConfirmable;
import com.semiheren.lorecaravan.account.internal.validation.PasswordsMatch;
import com.semiheren.lorecaravan.account.internal.validation.ValidPassword;

@PasswordsMatch
public record RegisterRequest(
        @NotBlank(message = "{validation.required}")
        @Size(min = 3, max = 24, message = "{validation.username.size}")
        @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "{validation.username.pattern}")
        String username,

        @NotBlank(message = "{validation.required}")
        @Size(max = 254, message = "{validation.email.size}")
        @Email(message = "{validation.email.invalid}")
        String email,

        @ValidPassword
        String password,

        @NotBlank(message = "{validation.required}")
        String passwordConfirm,

        @NotNull(message = "{validation.terms.required}")
        @AssertTrue(message = "{validation.terms.required}")
        Boolean acceptTerms) implements PasswordConfirmable {
}
