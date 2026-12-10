package com.semiheren.lorecaravan.account.internal.dto;

import jakarta.validation.constraints.NotBlank;

import com.semiheren.lorecaravan.account.internal.validation.PasswordConfirmable;
import com.semiheren.lorecaravan.account.internal.validation.PasswordsMatch;
import com.semiheren.lorecaravan.account.internal.validation.ValidPassword;

@PasswordsMatch
public record ResetPasswordRequest(
        @NotBlank String token,
        @ValidPassword String password,
        @NotBlank(message = "{validation.required}") String passwordConfirm) implements PasswordConfirmable {
}
