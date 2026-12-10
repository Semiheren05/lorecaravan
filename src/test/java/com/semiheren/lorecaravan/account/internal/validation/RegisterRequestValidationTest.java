package com.semiheren.lorecaravan.account.internal.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.semiheren.lorecaravan.account.internal.dto.RegisterRequest;

/** Bean Validation rules of the sign-up form (username, e-mail, password, terms). */
class RegisterRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private static Set<String> invalidFields(String username, String email, String password, String confirm,
            Boolean terms) {
        return validator.validate(new RegisterRequest(username, email, password, confirm, terms)).stream()
                .map(ConstraintViolation::getPropertyPath).map(Object::toString).collect(Collectors.toSet());
    }

    private static Set<String> invalidFields(String username) {
        return invalidFields(username, "a@example.com", "long-enough-pass", "long-enough-pass", true);
    }

    @Test
    void gecerliForm_hataYok() {
        assertThat(invalidFields("semih_01", "a@example.com", "long-enough-pass", "long-enough-pass", true))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "ABC_123", "a_b", "aaaaaaaaaaaaaaaaaaaaaaaa"})
    void gecerliKullaniciAdlari_kabulEdilir(String username) {
        assertThat(invalidFields(username)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "aaaaaaaaaaaaaaaaaaaaaaaaa", "with space", "tire-li", "nokta.li", "türkçe", "emoji\uD83D\uDE00x",
            "a@b"})
    void gecersizKullaniciAdlari_usernameHatasiVerir(String username) {
        assertThat(invalidFields(username)).contains("username");
    }

    @Test
    void bosVeNullKullaniciAdi_reddedilir() {
        assertThat(invalidFields("")).contains("username");
        assertThat(invalidFields("   ")).contains("username");
        assertThat(invalidFields(null)).contains("username");
    }

    @Test
    void gecersizEposta_reddedilir() {
        assertThat(invalidFields("semih", "not-an-email", "long-enough-pass", "long-enough-pass", true))
                .containsExactly("email");
        assertThat(invalidFields("semih", "", "long-enough-pass", "long-enough-pass", true)).contains("email");
        assertThat(invalidFields("semih", "a".repeat(250) + "@b.co", "long-enough-pass", "long-enough-pass", true))
                .contains("email");
    }

    @Test
    void kisaSifre_reddedilir_veYetmisIkiBaytSiniriUygulanir() {
        assertThat(invalidFields("semih", "a@example.com", "short", "short", true)).containsExactly("password");
        String ok = "é".repeat(36);
        String tooLong = "é".repeat(37);
        assertThat(invalidFields("semih", "a@example.com", ok, ok, true)).isEmpty();
        assertThat(invalidFields("semih", "a@example.com", tooLong, tooLong, true)).containsExactly("password");
    }

    @Test
    void sifreTekrariUyusmazsa_passwordConfirmHatasiVerir() {
        assertThat(invalidFields("semih", "a@example.com", "long-enough-pass", "different-pass-1", true))
                .containsExactly("passwordConfirm");
    }

    @Test
    void sartlarKabulEdilmezseVeyaYoksa_acceptTermsHatasiVerir() {
        assertThat(invalidFields("semih", "a@example.com", "long-enough-pass", "long-enough-pass", false))
                .containsExactly("acceptTerms");
        assertThat(invalidFields("semih", "a@example.com", "long-enough-pass", "long-enough-pass", null))
                .contains("acceptTerms");
    }
}
