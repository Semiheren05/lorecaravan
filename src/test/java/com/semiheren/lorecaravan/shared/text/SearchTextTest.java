package com.semiheren.lorecaravan.shared.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SearchTextTest {

    @Test
    void nullBosVeBosluk_bosDoner() {
        assertThat(SearchText.clean(null)).isEmpty();
        assertThat(SearchText.clean("   ")).isEmpty();
    }

    @Test
    void nulVeKontrolKarakterleri_silinir() {
        assertThat(SearchText.clean("a\u0000b\u0001c\u007fd\te\nf\u0085g")).isEqualTo("abcdefg");
        assertThat(SearchText.clean("\u0000")).isEmpty();
    }

    @Test
    void kirpilirVeUzunlukSiniriUygulanir() {
        assertThat(SearchText.clean("  hello  ")).isEqualTo("hello");
        assertThat(SearchText.clean("x".repeat(500))).hasSize(SearchText.MAX_LENGTH);
        assertThat(SearchText.clean("abcdef", 3)).isEqualTo("abc");
    }

    @Test
    void likeDeseni_ozelKarakterleriKacirir() {
        assertThat(SearchText.likePattern("A%_!b")).isEqualTo("%a!%!_!!b%");
    }
}
