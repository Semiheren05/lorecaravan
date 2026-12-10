package com.semiheren.lorecaravan.account.internal.event;

/** Published after a user registered; carries the raw verification token for the e-mail. */
public record UserRegistered(String email, String username, String verificationToken) {
}
