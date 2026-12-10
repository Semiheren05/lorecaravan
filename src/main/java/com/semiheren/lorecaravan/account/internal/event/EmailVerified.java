package com.semiheren.lorecaravan.account.internal.event;

/** Published (inside the verifying transaction) when a user has just verified their e-mail address. */
public record EmailVerified(long userId) {
}
