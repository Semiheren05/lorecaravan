package com.semiheren.lorecaravan.shared.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SlugifyTest {

    @Test
    void aksanliTurkceVeOzelHarfler_asciiSluraDonusur() {
        assertThat(Slugify.slugify("Éire Tâle: Ünï Ğüzel ı", 120)).isEqualTo("eire-tale-uni-guzel-i");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "ı|i", "İstanbul|istanbul", "Łódź|lodz", "Øresund|oresund", "Đorđe|dorde", "Straße|strasse",
            "Şişli Çarşı|sisli-carsi"})
    void ozelHarfler_karsiligiylaDegistirilir(String input, String expected) {
        assertThat(Slugify.slugify(input, 120)).isEqualTo(expected);
    }

    @Test
    void ciftBosluklarVeTireler_tekTireyeInsirgenir() {
        assertThat(Slugify.slugify("a   b---c  -  d", 120)).isEqualTo("a-b-c-d");
    }

    @Test
    void basVeSondakiTireVeBosluklar_atilir() {
        assertThat(Slugify.slugify("  --Hello World!--  ", 120)).isEqualTo("hello-world");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "!!!???", "---", "★☆"})
    void bosVeyaYalnizcaSembolGirdi_bosSlugVerir(String input) {
        assertThat(Slugify.slugify(input, 120)).isEmpty();
    }

    @Test
    void nullGirdi_bosSlugVerir() {
        assertThat(Slugify.slugify(null, 120)).isEmpty();
    }

    @Test
    void uzunGirdi_sinirdaKesilir() {
        assertThat(Slugify.slugify("a".repeat(300), 120)).hasSize(120);
    }

    @Test
    void sinirdaKesilenSlug_tireyleBitmez() {
        assertThat(Slugify.slugify("a".repeat(119) + " b", 120)).isEqualTo("a".repeat(119));
    }

    @Test
    void tamSinirUzunlugundakiGirdi_degismez() {
        assertThat(Slugify.slugify("b".repeat(120), 120)).hasSize(120);
    }

    @Test
    void sifirSinir_bosSlugVerir() {
        assertThat(Slugify.slugify("abc", 0)).isEmpty();
    }

    @Test
    void sayilarKorunur_buyukHarfKucultulur() {
        assertThat(Slugify.slugify("Patch 1.10 NOTES", 120)).isEqualTo("patch-1-10-notes");
    }
}
