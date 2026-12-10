package com.semiheren.lorecaravan.catalog.internal.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ValidLinksValidator implements ConstraintValidator<ValidLinks, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return LinkParser.parseOrNull(value) != null;
    }
}
