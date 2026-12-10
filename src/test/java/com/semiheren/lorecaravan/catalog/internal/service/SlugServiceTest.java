package com.semiheren.lorecaravan.catalog.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SlugServiceTest {

    @Mock
    GameRepository gameRepository;

    @Test
    void aksanliTurkceVeOzelHarfler_asciiSluraDonusur() {
        assertThat(SlugService.slugify("Éire Tâle: Ünï Ğüzel ı", 120)).isEqualTo("eire-tale-uni-guzel-i");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "ı|i", "İstanbul|istanbul", "Łódź|lodz", "Øresund|oresund", "Đorđe|dorde", "Straße|strasse",
            "Şişli Çarşı|sisli-carsi"})
    void ozelHarfler_karsiligiylaDegistirilir(String input, String expected) {
        assertThat(SlugService.slugify(input, 120)).isEqualTo(expected);
    }

    @Test
    void ciftBosluklarVeTireler_tekTireyeinsirgenir() {
        assertThat(SlugService.slugify("a   b---c  -  d", 120)).isEqualTo("a-b-c-d");
    }

    @Test
    void basVeSondakiTireVeBosluklar_atilir() {
        assertThat(SlugService.slugify("  --Hello World!--  ", 120)).isEqualTo("hello-world");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "!!!???", "---", "★☆"})
    void bosVeyaYalnizcaSembolGirdi_bosSlugVerir(String input) {
        assertThat(SlugService.slugify(input, 120)).isEmpty();
    }

    @Test
    void nullGirdi_bosSlugVerir() {
        assertThat(SlugService.slugify(null, 120)).isEmpty();
    }

    @Test
    void uzunGirdi_sinirdaKesilir() {
        assertThat(SlugService.slugify("a".repeat(300), SlugService.GAME_SLUG_MAX)).hasSize(120);
    }

    @Test
    void sinirdaKesilenSlug_tireyleBitmez() {
        String input = "a".repeat(119) + " b";
        assertThat(SlugService.slugify(input, 120)).isEqualTo("a".repeat(119));
    }

    @Test
    void tamSinirUzunlugundakiGirdi_degismez() {
        assertThat(SlugService.slugify("b".repeat(120), 120)).hasSize(120);
    }

    @ParameterizedTest
    @ValueSource(strings = {"request", "requests", "new"})
    void rezerveSluglar_rezerveSayilir(String slug) {
        assertThat(SlugService.isReserved(slug)).isTrue();
        assertThat(new SlugService(gameRepository).isTaken(slug, null)).isTrue();
    }

    @Test
    void normalSlug_rezerveDegil() {
        assertThat(SlugService.isReserved("elden-ring")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"request", "Requests", "NEW"})
    void rezerveAdliOyun_ekIleUretilir(String name) {
        String slug = new SlugService(gameRepository).uniqueGameSlug(name, null);

        assertThat(slug).isEqualTo(SlugService.slugify(name, 120) + "-2");
    }

    @Test
    void cakismadaSirasiylaIkiVeUcEklenir() {
        when(gameRepository.existsBySlug("elden-ring")).thenReturn(true);
        when(gameRepository.existsBySlug("elden-ring-2")).thenReturn(true);

        assertThat(new SlugService(gameRepository).uniqueGameSlug("Elden Ring", null)).isEqualTo("elden-ring-3");
    }

    @Test
    void cakisma_yoksaTemelSlugDoner() {
        assertThat(new SlugService(gameRepository).uniqueGameSlug("Elden Ring", null)).isEqualTo("elden-ring");
    }

    @Test
    void duzenlemede_kendiIdsiDisarida_tutulur() {
        when(gameRepository.existsBySlugAndIdNot("elden-ring", 7L)).thenReturn(false);
        when(gameRepository.existsBySlug("elden-ring")).thenReturn(true);

        assertThat(new SlugService(gameRepository).uniqueGameSlug("Elden Ring", 7L)).isEqualTo("elden-ring");
    }

    @Test
    void sembolluAd_gameSlugunaDuser() {
        assertThat(new SlugService(gameRepository).uniqueGameSlug("???", null)).isEqualTo("game");
    }

    @Test
    void cokUzunAd_ekliSlugBileSinirisAsmaz() {
        when(gameRepository.existsBySlug("a".repeat(115))).thenReturn(true);

        String slug = new SlugService(gameRepository).uniqueGameSlug("a".repeat(300), null);

        assertThat(slug).isEqualTo("a".repeat(115) + "-2");
        assertThat(slug.length()).isLessThanOrEqualTo(SlugService.GAME_SLUG_MAX);
    }
}
