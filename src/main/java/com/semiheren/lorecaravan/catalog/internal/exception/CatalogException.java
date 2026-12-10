package com.semiheren.lorecaravan.catalog.internal.exception;

/** Business rule violation in the catalog. Controllers translate the reason into a form error or flash message. */
public class CatalogException extends RuntimeException {

    public enum Reason {
        SLUG_TAKEN,
        PATCH_VERSION_TAKEN,
        REQUEST_LIMIT_REACHED,
        REQUEST_NOT_PENDING,
        INVALID_LINKS
    }

    private final Reason reason;

    public CatalogException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
