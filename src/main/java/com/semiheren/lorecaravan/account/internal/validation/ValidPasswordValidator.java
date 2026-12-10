package com.semiheren.lorecaravan.account.internal.validation;

import java.nio.charset.StandardCharsets;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ValidPasswordValidator implements ConstraintValidator<ValidPassword, String> {

    public static final int MIN_CHARS = 10;
    public static final int MAX_BYTES = 72;

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value != null
                && value.codePointCount(0, value.length()) >= MIN_CHARS
                && value.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES;
    }
}
