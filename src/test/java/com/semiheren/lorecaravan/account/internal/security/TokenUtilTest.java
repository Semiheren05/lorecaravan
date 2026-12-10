package com.semiheren.lorecaravan.account.internal.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class TokenUtilTest {

    @Test
    void sha256Hex_bilinenVektorleUyusur() {
        assertThat(TokenUtil.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(TokenUtil.sha256Hex(""))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }

    @Test
    void sha256Hex_altmisDortKucukHarfliHexUretirVeDeterministiktir() {
        String hash = TokenUtil.sha256Hex("çok baytlı değer ✓");

        assertThat(hash).matches("[0-9a-f]{64}");
        assertThat(TokenUtil.sha256Hex("çok baytlı değer ✓")).isEqualTo(hash);
        assertThat(TokenUtil.sha256Hex("çok baytlı değer ✗")).isNotEqualTo(hash);
    }

    @Test
    void newToken_kirkUcKarakterUrlGuvenliVePaddingsizdir() {
        String token = TokenUtil.newToken();

        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
    }

    @Test
    void newToken_tekrarEtmez() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            tokens.add(TokenUtil.newToken());
        }

        assertThat(tokens).hasSize(1000);
    }
}
