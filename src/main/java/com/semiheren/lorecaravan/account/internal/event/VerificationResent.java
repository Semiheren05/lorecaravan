package com.semiheren.lorecaravan.account.internal.event;

public record VerificationResent(String email, String username, String verificationToken) {
}
