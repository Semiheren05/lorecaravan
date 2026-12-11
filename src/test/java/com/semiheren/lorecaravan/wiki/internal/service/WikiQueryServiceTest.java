package com.semiheren.lorecaravan.wiki.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WikiQueryServiceTest {

    @Mock WikiPageRepository pageRepository;
    @Mock WikiRevisionRepository revisionRepository;
    @Mock WikiAccess access;
    @Mock WikiRenderService renderService;
    @Mock AccountApi accountApi;

    private WikiQueryService service;

    @BeforeEach
    void setUp() {
        service = new WikiQueryService(pageRepository, revisionRepository, access, renderService, new DiffService(),
                accountApi);
        when(access.requireGame("game")).thenReturn(new GameSummary(3, "game", "Game", false));
    }

    @Test
    void likeDeseni_yuzdeAltCizgiVeUndelemeKacirilir() {
        assertThat(WikiQueryService.likePattern("50%_off!")).isEqualTo("%50!%!_off!!%");
    }

    @Test
    void likeDeseni_kucukHarfeCevrilir_bosSorguHepsiniEslestirir() {
        assertThat(WikiQueryService.likePattern("ABC")).isEqualTo("%abc%");
        assertThat(WikiQueryService.likePattern("")).isEqualTo("%%");
    }

    @Test
    void indeks_sorguBoslukAtarVe100deKirpar() {
        var index = service.index("game", "  " + "x".repeat(150) + " ", null);

        assertThat(index.query()).hasSize(WikiQueryService.MAX_QUERY);
    }

    @Test
    void indeks_nullSorgu_bosSorguOlur() {
        assertThat(service.index("game", null, null).query()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "", "  ", "1.5", "9999999999999999999999", "-"})
    void diff_sayiOlmayanId_400(String raw) {
        assertThatThrownBy(() -> service.diff("game", "p", raw, "1", null)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void diff_idYoksa_400() {
        assertThatThrownBy(() -> service.diff("game", "p", null, null, null)).isInstanceOf(BadRequestException.class);
    }
}
