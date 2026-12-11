package com.semiheren.lorecaravan.build.internal.exception;

import java.util.Map;

/**
 * The submitted build or recipe breaks a rule that bean validation cannot express. Maps form field names to
 * message keys.
 */
public class ContentValidationException extends RuntimeException {

    private final transient Map<String, String> errors;

    public ContentValidationException(Map<String, String> errors) {
        super("Invalid content: " + errors.keySet());
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
