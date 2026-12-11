package com.semiheren.lorecaravan.shared.error;

/** Thrown when the signed-in user may not perform an action. */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
