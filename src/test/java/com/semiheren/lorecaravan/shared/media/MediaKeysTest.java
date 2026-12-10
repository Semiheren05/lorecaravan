package com.semiheren.lorecaravan.shared.media;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MediaKeysTest {

    @ParameterizedTest
    @ValueSource(strings = {"png", "jpg", "webp"})
    void uuidVeDesteklenenUzanti_gecerli(String extension) {
        assertThat(MediaKeys.isValid(UUID.randomUUID() + "." + extension)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "abc.png",
            "../etc/passwd",
            "..%2Fetc%2Fpasswd",
            "../123e4567-e89b-12d3-a456-426614174000.png",
            "sub/123e4567-e89b-12d3-a456-426614174000.png",
            "123e4567-e89b-12d3-a456-426614174000.gif",
            "123e4567-e89b-12d3-a456-426614174000.jpeg",
            "123e4567-e89b-12d3-a456-426614174000.png.exe",
            "123e4567-e89b-12d3-a456-426614174000",
            "123E4567-E89B-12D3-A456-426614174000.png",
            "123e4567-e89b-12d3-a456-42661417400.png",
            "123e4567-e89b-12d3-a456-4266141740000.png",
            "123e4567-e89b-12d3-a456-426614174000.png\n",
            " 123e4567-e89b-12d3-a456-426614174000.png",
            "123e4567-e89b-12d3-a456-42661417400g.png"})
    void gecersizAnahtarlar_reddedilir(String key) {
        assertThat(MediaKeys.isValid(key)).isFalse();
    }

    @Test
    void urlFor_mediaYoluOnekler() {
        assertThat(MediaKeys.urlFor("k.png")).isEqualTo("/media/k.png");
    }
}
