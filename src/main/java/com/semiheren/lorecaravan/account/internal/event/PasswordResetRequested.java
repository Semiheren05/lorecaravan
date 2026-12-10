package com.semiheren.lorecaravan.account.internal.event;

public record PasswordResetRequested(String email, String username, String resetToken) {
}
