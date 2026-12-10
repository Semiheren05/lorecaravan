package com.semiheren.lorecaravan.account.internal.exception;

/** Business rule violation in the account module. */
public class AccountException extends RuntimeException {

    public enum Reason {
        USERNAME_TAKEN, EMAIL_TAKEN, INVALID_CREDENTIALS, EMAIL_NOT_VERIFIED, ACCOUNT_NOT_ACTIVE, INVALID_TOKEN
    }

    private final Reason reason;

    public AccountException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
