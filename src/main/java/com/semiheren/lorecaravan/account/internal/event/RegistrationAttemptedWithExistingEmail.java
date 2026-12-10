package com.semiheren.lorecaravan.account.internal.event;

/** Someone submitted the sign-up form with an e-mail address that already has an account. */
public record RegistrationAttemptedWithExistingEmail(String email, String username, boolean emailVerified) {
}
