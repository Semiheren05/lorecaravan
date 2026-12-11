package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Build list: filters, sorting, paging, malformed parameters and the HTMX fragment. */
class BuildListTests extends BuildIntegrationTestBase {

    private Mmo game;
    private TestUser author;

    @BeforeEach
    void setUp() {
        game = createMmo();
        author = createActiveUser();
    }

    private String list(String query) throws Exception {
        return mockMvc.perform(get(game.buildsUrl() + query)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
    }

    private static int indexOf(String html, String marker) {
        int index = html.indexOf(marker);
        assertThat(index).as("'%s' should be in the page", marker).isNotNegative();
        return index;
    }

    @Test
    void bosListe_bosMesajiGosterir() throws Exception {
        mockMvc.perform(get(game.buildsUrl())).andExpect(status().isOk())
                .andExpect(content().string(containsString("No builds found.")));
    }

    @Test
    void anonimKullaniciListeyiGorur() throws Exception {
        String title = "Visible " + unique();
        insertBuild(game, author.id(), title);

        assertThat(list("")).contains(title);
    }

    @Test
    void sinifFiltresi_sadeceOSinifinBuildleriniGosterir() throws Exception {
        long mageClass = createClass(game.id(), "mage", "Mage");
        String warriorTitle = "WarriorBuild" + unique();
        String mageTitle = "MageBuild" + unique();
        insertBuild(game, author.id(), warriorTitle);
        insertBuild(game, author.id(), mageTitle, mageClass, game.patchId(), "PVE", 0, "PUBLISHED", "0 seconds");

        String html = list("?cls=mage");

        assertThat(html).contains(mageTitle).doesNotContain(warriorTitle);
    }

    @Test
    void oyunTarziFiltresi_pvpSadecePvpGosterir() throws Exception {
        String pve = "PveBuild" + unique();
        String pvp = "PvpBuild" + unique();
        insertBuild(game, author.id(), pve);
        insertBuild(game, author.id(), pvp, game.classId(), game.patchId(), "PVP", 0, "PUBLISHED", "0 seconds");

        String html = list("?playstyle=PVP");

        assertThat(html).contains(pvp).doesNotContain(pve);
    }

    @Test
    void yamaFiltresi_vesadeceGuncelYama() throws Exception {
        long newPatch = createPatch(game.id(), "2.0", LocalDate.of(2025, 6, 1));
        String oldTitle = "OldPatchBuild" + unique();
        String newTitle = "NewPatchBuild" + unique();
        insertBuild(game, author.id(), oldTitle);
        insertBuild(game, author.id(), newTitle, game.classId(), newPatch, "PVE", 0, "PUBLISHED", "0 seconds");

        assertThat(list("?patch=1.0")).contains(oldTitle).doesNotContain(newTitle);
        assertThat(list("?patch=2.0")).contains(newTitle).doesNotContain(oldTitle);
        assertThat(list("?current=true")).contains(newTitle).doesNotContain(oldTitle);
        assertThat(list("?current=on")).contains(newTitle).doesNotContain(oldTitle);
        assertThat(list("?current=false")).contains(newTitle).contains(oldTitle);
    }

    @Test
    void filtrelerBirlikteCalisir() throws Exception {
        long mageClass = createClass(game.id(), "mage", "Mage");
        String match = "Match" + unique();
        String wrongStyle = "WrongStyle" + unique();
        String wrongClass = "WrongClass" + unique();
        insertBuild(game, author.id(), match, mageClass, game.patchId(), "PVP", 0, "PUBLISHED", "0 seconds");
        insertBuild(game, author.id(), wrongStyle, mageClass, game.patchId(), "PVE", 0, "PUBLISHED", "0 seconds");
        insertBuild(game, author.id(), wrongClass, game.classId(), game.patchId(), "PVP", 0, "PUBLISHED",
                "0 seconds");

        String html = list("?cls=mage&playstyle=PVP&patch=1.0");

        assertThat(html).contains(match).doesNotContain(wrongStyle).doesNotContain(wrongClass);
    }

    @Test
    void topSiralama_yuksekSkorUsteGelir_varsayilanTopTur() throws Exception {
        String low = "LowScore" + unique();
        String high = "HighScore" + unique();
        String mid = "MidScore" + unique();
        insertBuild(game, author.id(), low, game.classId(), game.patchId(), "PVE", 1, "PUBLISHED", "0 seconds");
        insertBuild(game, author.id(), high, game.classId(), game.patchId(), "PVE", 50, "PUBLISHED", "0 seconds");
        insertBuild(game, author.id(), mid, game.classId(), game.patchId(), "PVE", 10, "PUBLISHED", "0 seconds");

        for (String query : new String[] {"", "?sort=top"}) {
            String html = list(query);
            assertThat(indexOf(html, high)).isLessThan(indexOf(html, mid));
            assertThat(indexOf(html, mid)).isLessThan(indexOf(html, low));
        }
    }

    @Test
    void yeniSiralama_enSonOlusturulanUsteGelir() throws Exception {
        String oldest = "Oldest" + unique();
        String newest = "Newest" + unique();
        String middle = "Middle" + unique();
        insertBuild(game, author.id(), oldest, game.classId(), game.patchId(), "PVE", 99, "PUBLISHED", "3 days");
        insertBuild(game, author.id(), newest, game.classId(), game.patchId(), "PVE", 0, "PUBLISHED", "1 minute");
        insertBuild(game, author.id(), middle, game.classId(), game.patchId(), "PVE", 5, "PUBLISHED", "1 day");

        String html = list("?sort=new");

        assertThat(indexOf(html, newest)).isLessThan(indexOf(html, middle));
        assertThat(indexOf(html, middle)).isLessThan(indexOf(html, oldest));
    }

    @Test
    void trendSiralamasi_yeniYuksekSkorluEskiYuksekSkorludanOnceGelir() throws Exception {
        String oldHigh = "OldHigh" + unique();
        String newHigh = "NewHigh" + unique();
        insertBuild(game, author.id(), oldHigh, game.classId(), game.patchId(), "PVE", 100, "PUBLISHED", "30 days");
        insertBuild(game, author.id(), newHigh, game.classId(), game.patchId(), "PVE", 10, "PUBLISHED", "1 hour");

        String trending = list("?sort=trending");
        String top = list("?sort=top");

        assertThat(indexOf(trending, newHigh)).isLessThan(indexOf(trending, oldHigh));
        assertThat(indexOf(top, oldHigh)).isLessThan(indexOf(top, newHigh));
    }

    @Test
    void trendSiralamasi_filtreVeSayfalamayla_500Vermez() throws Exception {
        for (int i = 0; i < 3; i++) {
            insertBuild(game, author.id(), "Trend" + i + unique(), game.classId(), game.patchId(), "PVP", i,
                    "PUBLISHED", i + " hours");
        }

        list("?sort=trending&playstyle=PVP&cls=warrior&patch=1.0&page=0");
        list("?sort=trending&page=3");
    }

    @Test
    void silinenVeGizlenenBuildler_listedeYok() throws Exception {
        String deleted = "Gone" + unique();
        String hidden = "Hid" + unique();
        String shown = "Shown" + unique();
        insertBuild(game, author.id(), deleted, game.classId(), game.patchId(), "PVE", 0, "DELETED", "0 seconds");
        insertBuild(game, author.id(), hidden, game.classId(), game.patchId(), "PVE", 0, "HIDDEN", "0 seconds");
        insertBuild(game, author.id(), shown);

        String html = list("");

        assertThat(html).contains(shown).doesNotContain(deleted).doesNotContain(hidden);
    }

    @Test
    void sayfalama_yirmiKayitSayfaBasina() throws Exception {
        String token = unique();
        for (int i = 0; i < 25; i++) {
            insertBuild(game, author.id(), "Pg" + String.format("%02d", i) + token, game.classId(), game.patchId(),
                    "PVE", 0, "PUBLISHED", (25 - i) + " minutes");
        }

        String first = list("?sort=new");
        String second = list("?sort=new&page=1");

        int onFirst = 0;
        int onSecond = 0;
        for (int i = 0; i < 25; i++) {
            String title = "Pg" + String.format("%02d", i) + token;
            boolean a = first.contains(title);
            boolean b = second.contains(title);
            assertThat(a ^ b).as(title + " must be on exactly one page").isTrue();
            onFirst += a ? 1 : 0;
            onSecond += b ? 1 : 0;
        }
        assertThat(onFirst).isEqualTo(20);
        assertThat(onSecond).isEqualTo(5);
        assertThat(second).contains("Pg00" + token); // the oldest builds are on page 2 (sort=new)
    }

    @Test
    void sonSayfadanSonrasi_bosListeDonerHataVermez() throws Exception {
        insertBuild(game, author.id(), "Only" + unique());

        assertThat(list("?page=5")).contains("No builds found.");
    }

    @Test
    void bozukParametreler_500Vermez() throws Exception {
        insertBuild(game, author.id(), "Resilient" + unique());
        String[] queries = {
                "?page=abc", "?page=-1", "?page=99999999999999999999", "?page=1e3", "?page=",
                "?sort=zzz", "?sort=%27%3B%20drop%20table%20builds", "?cls=%00", "?cls=<script>",
                "?playstyle=NOPE", "?playstyle=pvp", "?patch=%3C%3E", "?patch=", "?current=maybe",
                "?cls=a&cls=b&sort=new&sort=top", "?unknown=1&page=2&page=x"
        };
        for (String query : queries) {
            mockMvc.perform(get(game.buildsUrl() + query)).andExpect(status().isOk());
        }
    }

    @Test
    void bilinmeyenSinifFiltresi_filtreYokSayilir() throws Exception {
        String title = "Anything" + unique();
        insertBuild(game, author.id(), title);

        assertThat(list("?cls=does-not-exist")).contains(title);
    }

    @Test
    void htmxIstegi_sadeceParcayiDoner_tamSayfadaLayoutVar() throws Exception {
        String title = "Fragment" + unique();
        insertBuild(game, author.id(), title);

        String fragment = mockMvc.perform(get(game.buildsUrl()).header("HX-Request", "true"))
                .andExpect(status().isOk())
                .andExpect(header().stringValues("Vary", org.hamcrest.Matchers.hasItems("HX-Request",
                        "HX-History-Restore-Request")))
                .andReturn().getResponse().getContentAsString();
        String full = list("");

        assertThat(fragment).contains(title).doesNotContain("<html").doesNotContain("<!DOCTYPE");
        assertThat(full).contains(title).contains("<html");
    }

    @Test
    void htmxGecmisGeriYuklemesi_tamSayfaDoner() throws Exception {
        insertBuild(game, author.id(), "History" + unique());

        mockMvc.perform(get(game.buildsUrl()).header("HX-Request", "true").header("HX-History-Restore-Request", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<html")));
    }

    @Test
    void yazarAdiGosterilir_silinmisHesapIcinHataVermez() throws Exception {
        String own = "Authored" + unique();
        String orphan = "Orphan" + unique();
        insertBuild(game, author.id(), own);
        insertBuild(game, null, orphan);

        String html = list("");

        assertThat(html).contains(own).contains(orphan).contains(author.username());
    }

    @Test
    void mmorpgOlmayanOyunda_liste404() throws Exception {
        String name = uniqueName("NotMmo");
        createGame(slug(name), name, "PUBLISHED", false, null);

        mockMvc.perform(get("/games/" + slug(name) + "/builds")).andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("Exception"))));
    }

    @Test
    void metaAciklamalari_mesajAnahtarlarindanGelir() throws Exception {
        String title = "Meta " + unique();
        String item = "Elixir " + unique();
        long id = insertBuild(game, author.id(), title);
        long recipeId = insertRecipe(game, author.id(), item, "Alchemy", game.patchId(), "PUBLISHED");

        mockMvc.perform(get(game.buildsUrl())).andExpect(status().isOk())
                .andExpect(content().string(containsString("content=\"Builds for " + game.name() + "\"")));
        mockMvc.perform(get(game.recipesUrl())).andExpect(status().isOk())
                .andExpect(content().string(containsString("content=\"Crafting recipes for " + game.name() + "\"")));
        mockMvc.perform(get(buildUrl(game, id, title))).andExpect(status().isOk())
                .andExpect(content().string(containsString(title + " - Warrior PVE build for " + game.name())));
        mockMvc.perform(get(recipeUrl(game, recipeId, item))).andExpect(status().isOk())
                .andExpect(content().string(containsString(item + " - Alchemy recipe for " + game.name())));
    }
}
