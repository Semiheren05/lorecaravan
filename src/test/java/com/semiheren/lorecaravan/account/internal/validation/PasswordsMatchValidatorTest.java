package com.semiheren.lorecaravan.account.internal.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.validation.ConstraintValidatorContext;

import org.junit.jupiter.api.Test;

class PasswordsMatchValidatorTest {

    private final PasswordsMatchValidator validator = new PasswordsMatchValidator();
    private final ConstraintValidatorContext context = mock(ConstraintValidatorContext.class, RETURNS_DEEP_STUBS);

    private static PasswordConfirmable form(String password, String confirm) {
        return new PasswordConfirmable() {
            @Override
            public String password() {
                return password;
            }

            @Override
            public String passwordConfirm() {
                return confirm;
            }
        };
    }

    @Test
    void ayniSifreler_gecerli() {
        assertThat(validator.isValid(form("secret-pass-1", "secret-pass-1"), context)).isTrue();
        verifyNoInteractions(context);
    }

    @Test
    void farkliSifreler_gecersizVeHataConfirmAlaninaBaglanir() {
        when(context.getDefaultConstraintMessageTemplate()).thenReturn("{validation.password.mismatch}");

        assertThat(validator.isValid(form("secret-pass-1", "secret-pass-2"), context)).isFalse();

        verify(context).disableDefaultConstraintViolation();
        verify(context).buildConstraintViolationWithTemplate("{validation.password.mismatch}");
    }

    @Test
    void buyukKucukHarfFarki_eslesmeSayilmaz() {
        assertThat(validator.isValid(form("Secret-Pass-1", "secret-pass-1"), context)).isFalse();
    }

    @Test
    void nullDegerler_alanKisitlamalarinaBirakilir() {
        assertThat(validator.isValid(null, context)).isTrue();
        assertThat(validator.isValid(form(null, "x"), context)).isTrue();
        assertThat(validator.isValid(form("x", null), context)).isTrue();
    }
}
