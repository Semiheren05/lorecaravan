package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MvcResult;

/** GET /games: visibility, filters, sorting, paging and malformed parameters. */
class CatalogListTests extends CatalogIntegrationTestBase {

    @Test
    void yalnizcaYayinlanmisOyunlarListelenir() throws Exception {
        String published = uniqueName("Published");
        String draft = uniqueName("Draft");
        createPublishedGame(published);
        createGame(slug(draft), draft, "DRAFT");

        mockMvc.perform(get("/games"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(published)))
                .andExpect(content().string(not(containsString(draft))));
    }

    @Test
    void oyunYokken_bosListeMesajiGorunur() throws Exception {
        mockMvc.perform(get("/games"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No games found.")));
    }

    @Test
    void turFiltresi_yalnizcaEslesenOyunlariGosterir() throws Exception {
        String rpg = uniqueName("RpgGame");
        String action = uniqueName("ActionGame");
        addGenre(createPublishedGame(rpg), "rpg");
        addGenre(createPublishedGame(action), "action");

        mockMvc.perform(get("/games").param("genre", "rpg"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(rpg)))
                .andExpect(content().string(not(containsString(action))));
    }

    @Test
    void platformFiltresi_yalnizcaEslesenOyunlariGosterir() throws Exception {
        String pc = uniqueName("PcGame");
        String switchGame = uniqueName("SwitchGame");
        addPlatform(createPublishedGame(pc), "pc");
        addPlatform(createPublishedGame(switchGame), "switch");

        mockMvc.perform(get("/games").param("platform", "switch"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(switchGame)))
                .andExpect(content().string(not(containsString(pc))));
    }

    @Test
    void mmorpgFiltresi_yalnizcaMmorpgOyunlariGosterir() throws Exception {
        String mmo = uniqueName("MmoGame");
        String solo = uniqueName("SoloGame");
        createGame(slug(mmo), mmo, "PUBLISHED", true, null);
        createPublishedGame(solo);

        mockMvc.perform(get("/games").param("mmorpg", "true"))
                .andExpect(content().string(containsString(mmo)))
                .andExpect(content().string(not(containsString(solo))));
        mockMvc.perform(get("/games"))
                .andExpect(content().string(containsString(mmo)))
                .andExpect(content().string(containsString(solo)));
    }

    @Test
    void filtreler_birlikteVeKesisimOlarakCalisir() throws Exception {
        String both = uniqueName("Both");
        String onlyGenre = uniqueName("OnlyGenre");
        long bothId = createPublishedGame(both);
        addGenre(bothId, "rpg");
        addPlatform(bothId, "pc");
        long genreOnly = createPublishedGame(onlyGenre);
        addGenre(genreOnly, "rpg");
        addPlatform(genreOnly, "linux");

        mockMvc.perform(get("/games").param("genre", "rpg").param("platform", "pc"))
                .andExpect(content().string(containsString(both)))
                .andExpect(content().string(not(containsString(onlyGenre))));
    }

    @Test
    void adaGoreSiralama_buyukKucukHarfeDuyarsizdir() throws Exception {
        createPublishedGame("charlie game");
        createPublishedGame("Alpha game");
        createPublishedGame("bravo game");

        String html = body(mockMvc.perform(get("/games").param("sort", "name")).andReturn());

        assertThat(html.indexOf("Alpha game")).isPositive()
                .isLessThan(html.indexOf("bravo game"))
                .isLessThan(html.indexOf("charlie game"));
        assertThat(html.indexOf("bravo game")).isLessThan(html.indexOf("charlie game"));
    }

    @Test
    void enYeniSiralamasi_cikisTarihineGoreVeTarihsizlerSonda() throws Exception {
        createGame("old-g", "Old game", "PUBLISHED", false, LocalDate.of(2010, 1, 1));
        createGame("new-g", "New game", "PUBLISHED", false, LocalDate.of(2024, 1, 1));
        createGame("none-g", "Aaa undated game", "PUBLISHED", false, null);

        String html = body(mockMvc.perform(get("/games").param("sort", "newest")).andReturn());

        assertThat(html.indexOf("New game")).isPositive().isLessThan(html.indexOf("Old game"));
        assertThat(html.indexOf("Old game")).isLessThan(html.indexOf("Aaa undated game"));
    }

    @Test
    void yirmiBesOyunda_ikinciSayfaTekOyunGosterir() throws Exception {
        for (int i = 1; i <= 25; i++) {
            createPublishedGame(String.format("Pg%02d game", i));
        }

        MvcResult first = mockMvc.perform(get("/games").param("sort", "name")).andExpect(status().isOk())
                .andExpect(content().string(containsString("rel=\"next\"")))
                .andReturn();
        MvcResult second = mockMvc.perform(get("/games").param("sort", "name").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("rel=\"prev\"")))
                .andExpect(content().string(containsString("Page 2 of 2")))
                .andReturn();

        assertThat(body(first)).contains("Pg01 game", "Pg24 game").doesNotContain("Pg25 game");
        assertThat(body(second)).contains("Pg25 game").doesNotContain("Pg01 game", "Pg24 game");
        assertThat(countOccurrences(body(first), "game-card-title")).isEqualTo(24);
        assertThat(countOccurrences(body(second), "game-card-title")).isEqualTo(1);
    }

    @Test
    void sayfaSinirinin_otesi_bosSayfaDonerHataVermez() throws Exception {
        createPublishedGame(uniqueName("Single"));

        mockMvc.perform(get("/games").param("page", "50"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No games found.")));
    }

    @Test
    void bilinmeyenTurVePlatform_500VermezBosListeDoner() throws Exception {
        createPublishedGame(uniqueName("Any"));

        mockMvc.perform(get("/games").param("genre", "yok-boyle-bir-tur").param("platform", "yok"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No games found.")));
    }

    @Test
    void negatifSayfa_ilkSayfayaDuser() throws Exception {
        String name = uniqueName("First");
        createPublishedGame(name);

        mockMvc.perform(get("/games").param("page", "-1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(name)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=abc", "page=99999999999", "mmorpg=maybe", "sort=drop table games",
            "genre=%00", "genre=%27%20OR%201%3D1", "platform=%25", "sort=%00"})
    void bozukParametreler_asla5xxVermez(String query) throws Exception {
        createPublishedGame(uniqueName("Robust"));

        MvcResult result = mockMvc.perform(get("/games?" + query)).andReturn();

        assertThat(result.getResponse().getStatus()).isLessThan(500);
    }

    @Test
    void bilinmeyenSiralama_adaGoreSiralamayaDuser() throws Exception {
        createPublishedGame("Zed game");
        createPublishedGame("Abe game");

        String html = body(mockMvc.perform(get("/games").param("sort", "bogus")).andExpect(status().isOk()).andReturn());

        assertThat(html.indexOf("Abe game")).isPositive().isLessThan(html.indexOf("Zed game"));
    }

    @Test
    void asiriBuyukSayfaNumarasi_500Vermez() throws Exception {
        createPublishedGame(uniqueName("Huge"));

        MvcResult result = mockMvc.perform(get("/games").param("page", "2147483647")).andReturn();

        assertThat(result.getResponse().getStatus()).isLessThan(500);
    }

    private static int countOccurrences(String text, String needle) {
        int count = 0;
        for (int i = text.indexOf(needle); i >= 0; i = text.indexOf(needle, i + needle.length())) {
            count++;
        }
        return count;
    }
}
