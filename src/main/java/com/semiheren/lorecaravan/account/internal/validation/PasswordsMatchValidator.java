package com.semiheren.lorecaravan.account.internal.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class PasswordsMatchValidator implements ConstraintValidator<PasswordsMatch, PasswordConfirmable> {

    @Override
    public boolean isValid(PasswordConfirmable form, ConstraintValidatorContext context) {
        if (form == null || form.password() == null || form.passwordConfirm() == null) {
            return true; // reported by the field constraints
        }
        if (form.password().equals(form.passwordConfirm())) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("passwordConfirm")
                .addConstraintViolation();
        return false;
    }
}
