package com.semiheren.lorecaravan.wiki.internal.exception;

import java.util.Map;

/**
 * The submitted page breaks a rule that bean validation cannot express. Maps form field names to message keys
 * (the empty name is a form-level error).
 */
public class WikiValidationException extends RuntimeException {

    private final transient Map<String, String> errors;

    public WikiValidationException(Map<String, String> errors) {
        super("Invalid wiki submission: " + errors.keySet());
        this.errors = Map.copyOf(errors);
    }

    public WikiValidationException(String field, String messageKey) {
        this(Map.of(field, messageKey));
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
