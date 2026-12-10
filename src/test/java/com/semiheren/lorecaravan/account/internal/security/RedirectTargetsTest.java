package com.semiheren.lorecaravan.account.internal.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class RedirectTargetsTest {

    @ParameterizedTest
    @ValueSource(strings = {"/", "/me", "/me?x=1", "/u/semih", "/a/b?c=d&e=f#frag", "/login?next=%2Fme"})
    void guvenliGoreliYollar_kabulEdilir(String target) {
        assertThat(RedirectTargets.isSafe(target)).isTrue();
        assertThat(RedirectTargets.orDefault(target)).isEqualTo(target);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"//evil.com", "https://evil.com", "http://evil.com/x", "/\\evil.com", "\\evil.com",
            "javascript:alert(1)", "me", "evil.com", "/a b", "/a\tb", "/a\nb", "/a\r\nSet-Cookie: x=y",
            "/a\\b", "/{x}", "/\u007f", "//", " /me"})
    void guvenliOlmayanHedefler_reddedilirVeAnasayfayaDoner(String target) {
        assertThat(RedirectTargets.isSafe(target)).isFalse();
        assertThat(RedirectTargets.orDefault(target)).isEqualTo("/");
    }

    @Test
    void uzunluk_sinirDegerleri() {
        String atLimit = "/" + "a".repeat(511);
        String overLimit = "/" + "a".repeat(512);

        assertThat(RedirectTargets.isSafe(atLimit)).isTrue();
        assertThat(RedirectTargets.isSafe(overLimit)).isFalse();
    }

    @Test
    void loginUrlFor_guvenliHedefiKodlayipEkler() {
        assertThat(RedirectTargets.loginUrlFor("/me?x=1")).isEqualTo("/login?next=%2Fme%3Fx%3D1");
        assertThat(RedirectTargets.loginUrlFor("/me")).isEqualTo("/login?next=%2Fme");
    }

    @Test
    void loginUrlFor_guvenliOlmayanVeNullHedefte_nextEklemez() {
        assertThat(RedirectTargets.loginUrlFor(null)).isEqualTo("/login");
        assertThat(RedirectTargets.loginUrlFor("//evil.com")).isEqualTo("/login");
    }
}
