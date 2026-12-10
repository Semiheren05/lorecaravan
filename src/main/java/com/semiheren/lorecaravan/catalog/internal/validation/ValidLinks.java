package com.semiheren.lorecaravan.catalog.internal.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/** At most five http/https URLs, one per line. Blank is valid. */
@Documented
@Constraint(validatedBy = ValidLinksValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidLinks {

    String message() default "{validation.links.invalid}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
