package com.semiheren.lorecaravan.build.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SlugsTest {

    @Test
    void basitBaslik_kucukHarfVeTireyeDonusur() {
        assertThat(Slugs.of("Fire Mage PvE Build", 100, "build")).isEqualTo("fire-mage-pve-build");
    }

    @Test
    void turkceVeAksanliKarakterler_sadelesir() {
        assertThat(Slugs.of("Işık Şövalyesi Çılgın Öğrenci Ünlü", 100, "build"))
                .isEqualTo("isik-sovalyesi-cilgin-ogrenci-unlu");
        assertThat(Slugs.of("Café Crème Straße", 100, "build")).isEqualTo("cafe-creme-strasse");
        assertThat(Slugs.of("İstanbul", 100, "build")).isEqualTo("istanbul");
    }

    @Test
    void ozelKarakterVeArdisikAyiricilar_tekTireOlur() {
        assertThat(Slugs.of("  --a!!b__c  ", 100, "build")).isEqualTo("a-b-c");
    }

    @Test
    void sadeceOzelKarakter_yedegeDuser() {
        assertThat(Slugs.of("!!!???", 100, "build")).isEqualTo("build");
        assertThat(Slugs.of("", 100, "recipe")).isEqualTo("recipe");
        assertThat(Slugs.of(null, 100, "recipe")).isEqualTo("recipe");
    }

    @Test
    void emojiVeCinceGibiLatinOlmayanMetin_yedegeDuser() {
        assertThat(Slugs.of("火法师", 100, "build")).isEqualTo("build");
    }

    @Test
    void uzunBaslik_kesilirVeSondaTireKalmaz() {
        String slug = Slugs.of("abc def ghi", 4, "build");

        assertThat(slug).isEqualTo("abc");
        assertThat(Slugs.of("a".repeat(300), 100, "build")).hasSize(100);
    }

    @Test
    void sadeceSayilar_korunur() {
        assertThat(Slugs.of("12345", 100, "build")).isEqualTo("12345");
    }
}
