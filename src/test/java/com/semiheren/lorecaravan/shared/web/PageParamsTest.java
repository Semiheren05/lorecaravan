package com.semiheren.lorecaravan.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PageParamsTest {

    @Test
    void gecerliSayi_aynenDoner() {
        assertThat(PageParams.page("3")).isEqualTo(3);
        assertThat(PageParams.page(" 7 ")).isEqualTo(7);
    }

    @Test
    void nullBosVeBozukGirdi_sifirDoner() {
        assertThat(PageParams.page(null)).isZero();
        assertThat(PageParams.page("")).isZero();
        assertThat(PageParams.page("   ")).isZero();
        assertThat(PageParams.page("abc")).isZero();
        assertThat(PageParams.page("1.5")).isZero();
        assertThat(PageParams.page("1e3")).isZero();
    }

    @Test
    void negatifSayi_sifirDoner() {
        assertThat(PageParams.page("-5")).isZero();
        assertThat(PageParams.page("-99999999999999999999")).isZero();
    }

    @Test
    void ustSinir_kirpilir() {
        assertThat(PageParams.page("10000")).isEqualTo(PageParams.MAX_PAGE);
        assertThat(PageParams.page("10001")).isEqualTo(PageParams.MAX_PAGE);
        assertThat(PageParams.page(String.valueOf(Long.MAX_VALUE))).isEqualTo(PageParams.MAX_PAGE);
    }

    @Test
    void longTasaranRakam_ustSinireKirpilir() {
        assertThat(PageParams.page("99999999999999999999999")).isEqualTo(PageParams.MAX_PAGE);
    }

    @Test
    void sinirDegerleri() {
        assertThat(PageParams.page("0")).isZero();
        assertThat(PageParams.page("9999")).isEqualTo(9999);
    }
}
