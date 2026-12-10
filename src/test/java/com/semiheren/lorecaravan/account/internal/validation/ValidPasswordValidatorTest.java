package com.semiheren.lorecaravan.account.internal.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ValidPasswordValidatorTest {

    private final ValidPasswordValidator validator = new ValidPasswordValidator();

    private boolean valid(String value) {
        return validator.isValid(value, null);
    }

    @Test
    void null_gecersiz() {
        assertThat(valid(null)).isFalse();
    }

    @Test
    void asciiSinirDegerleri_onKarakterGecerli_dokuzGecersiz() {
        assertThat(valid("a".repeat(9))).isFalse();
        assertThat(valid("a".repeat(10))).isTrue();
    }

    @Test
    void asciiUstSinir_yetmisIkiBaytGecerli_yetmisUcGecersiz() {
        assertThat(valid("a".repeat(72))).isTrue();
        assertThat(valid("a".repeat(73))).isFalse();
    }

    @Test
    void ikiBaytlikKarakterler_baytSiniriniAserse_gecersiz() {
        // "é" is 2 bytes in UTF-8: 36 chars = 72 bytes (ok), 37 chars = 74 bytes (too long)
        assertThat(valid("é".repeat(36))).isTrue();
        assertThat(valid("é".repeat(37))).isFalse();
    }

    @Test
    void dortBaytlikEmoji_baytSiniriVeKarakterSayisiBirlikteUygulanir() {
        // 18 emoji = 72 bytes
        assertThat(valid("\uD83D\uDE00".repeat(18))).isTrue();
        assertThat(valid("\uD83D\uDE00".repeat(19))).isFalse();
        // 9 emoji = 9 code points (18 UTF-16 units): below the 10 character minimum
        assertThat(valid("\uD83D\uDE00".repeat(9))).isFalse();
        assertThat(valid("\uD83D\uDE00".repeat(10))).isTrue();
    }

    @Test
    void uCBaytlikKarakterler_karisikSinir() {
        // "€" is 3 bytes: 24 chars = 72 bytes ok, 25 chars = 75 bytes
        assertThat(valid("€".repeat(24))).isTrue();
        assertThat(valid("€".repeat(25))).isFalse();
    }
}
