package com.semiheren.lorecaravan.shared.error;

/** Thrown when a request is syntactically valid but not acceptable (for example an unknown vote value). */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
