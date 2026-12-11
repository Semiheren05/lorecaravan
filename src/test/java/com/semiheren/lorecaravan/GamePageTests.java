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

/** GET /games/{slug} and its tabs: visibility, MMORPG patch info and HTMX content negotiation. */
class GamePageTests extends CatalogIntegrationTestBase {

    private long publishedWithFacts(String name) {
        long id = createPublishedGame(name);
        addGenre(id, "rpg");
        addPlatform(id, "pc");
        return id;
    }

    @Test
    void yayinlanmisOyun_200VeAdTurPlatformGelistiriciGorunur() throws Exception {
        String name = uniqueName("Visible");
        publishedWithFacts(name);

        mockMvc.perform(get("/games/" + slug(name)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>" + name + "</h1>")))
                .andExpect(content().string(containsString("href=\"/games?genre=rpg\"")))
                .andExpect(content().string(containsString(">RPG<")))
                .andExpect(content().string(containsString("href=\"/games?platform=pc\"")))
                .andExpect(content().string(containsString(">PC<")))
                .andExpect(content().string(containsString("Dev " + name)))
                .andExpect(content().string(not(containsString("This game is a draft"))));
    }

    @Test
    void taslakOyun_anonimIcin404() throws Exception {
        String name = uniqueName("Draft");
        createGame(slug(name), name, "DRAFT");

        mockMvc.perform(get("/games/" + slug(name))).andExpect(status().isNotFound());
    }

    @Test
    void taslakOyun_normalKullaniciIcin404() throws Exception {
        String name = uniqueName("Draft");
        createGame(slug(name), name, "DRAFT");
        TestUser user = createActiveUser();

        mockMvc.perform(get("/games/" + slug(name)).cookie(userCookie(user))).andExpect(status().isNotFound());
    }

    @Test
    void taslakOyun_adminIcin200VeTaslakUyarisiGorunur() throws Exception {
        String name = uniqueName("Draft");
        createGame(slug(name), name, "DRAFT");
        TestUser admin = createAdmin();

        mockMvc.perform(get("/games/" + slug(name)).cookie(adminCookie(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(name)))
                .andExpect(content().string(containsString("This game is a draft")));
    }

    @Test
    void olmayanSlug_404() throws Exception {
        mockMvc.perform(get("/games/boyle-bir-oyun-yok-" + unique())).andExpect(status().isNotFound());
    }

    @Test
    void olmayanSlugTarayiciIcin_404SayfasiDoner() throws Exception {
        mockMvc.perform(get("/games/boyle-bir-oyun-yok-" + unique()).accept("text/html"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("<html")));
    }

    @Test
    void mmorpgOyunda_guncelYamaEnYeniTarihliOlandir() throws Exception {
        String name = uniqueName("Mmo");
        long id = createGame(slug(name), name, "PUBLISHED", true, null);
        addPatch(id, "1.0", LocalDate.of(2024, 1, 1));
        addPatch(id, "2.0", LocalDate.of(2025, 6, 1));
        addPatch(id, "1.5", LocalDate.of(2024, 6, 1)); // inserted last but older than 2.0

        mockMvc.perform(get("/games/" + slug(name)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Current patch: 2.0 (2025-06-01)")));
    }

    @Test
    void mmorpgOyundaYamaYoksa_guncelYamaSatiriYoktur() throws Exception {
        String name = uniqueName("MmoNoPatch");
        createGame(slug(name), name, "PUBLISHED", true, null);

        mockMvc.perform(get("/games/" + slug(name)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Current patch"))));
    }

    @Test
    void mmorpgOlmayanOyun_yamasiOlsaDaGuncelYamaGostermez() throws Exception {
        String name = uniqueName("Solo");
        long id = createPublishedGame(name);
        addPatch(id, "1.0", LocalDate.of(2024, 1, 1));

        mockMvc.perform(get("/games/" + slug(name)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Current patch"))));
    }

    @Test
    void ayniGunluYamalarda_sonEklenenGuncelSayilir() throws Exception {
        String name = uniqueName("MmoTie");
        long id = createGame(slug(name), name, "PUBLISHED", true, null);
        addPatch(id, "3.0", LocalDate.of(2025, 1, 1));
        addPatch(id, "3.1", LocalDate.of(2025, 1, 1));

        mockMvc.perform(get("/games/" + slug(name)))
                .andExpect(content().string(containsString("Current patch: 3.1 (2025-01-01)")));
    }

    @Test
    void buildsSekmesi_mmorpgOlmayanOyundaIcin404() throws Exception {
        String name = uniqueName("Solo");
        createPublishedGame(name);

        mockMvc.perform(get("/games/" + slug(name) + "/builds")).andExpect(status().isNotFound());
    }

    @Test
    void buildsSekmesi_mmorpgOyundaIcin200() throws Exception {
        String name = uniqueName("Mmo");
        createGame(slug(name), name, "PUBLISHED", true, null);

        mockMvc.perform(get("/games/" + slug(name) + "/builds")).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"wiki", "discussion", "similar"})
    void digerSekmeler_200Doner(String tab) throws Exception {
        String name = uniqueName("Tabs");
        createPublishedGame(name);

        mockMvc.perform(get("/games/" + slug(name) + "/" + tab)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"wiki", "discussion", "similar", "builds"})
    void sekmeler_taslakOyundaAnonimIcin404(String tab) throws Exception {
        String name = uniqueName("DraftTabs");
        createGame(slug(name), name, "DRAFT", true, null);

        mockMvc.perform(get("/games/" + slug(name) + "/" + tab)).andExpect(status().isNotFound());
    }

    @Test
    void bilinmeyenSekme_404() throws Exception {
        String name = uniqueName("Tabs");
        createPublishedGame(name);

        MvcResult result = mockMvc.perform(get("/games/" + slug(name) + "/nope").cookie(userCookie(createActiveUser()))).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void htmxIstegi_yalnizcaFragmentDoner() throws Exception {
        String name = uniqueName("Htmx");
        createPublishedGame(name);

        MvcResult result = mockMvc.perform(get("/games/" + slug(name) + "/discussion").header("HX-Request", "true"))
                .andExpect(status().isOk())
                .andReturn();

        String html = body(result);
        assertThat(html).doesNotContain("<html").doesNotContain("<body").doesNotContain("<header")
                .doesNotContain("<footer");
        assertThat(html).contains("class=\"tabs\"").contains("Coming soon.");
        assertThat(html).contains("<title>" + name);
    }

    @Test
    void htmxOlmayanIstek_tamSayfaDoner() throws Exception {
        String name = uniqueName("Full");
        createPublishedGame(name);

        MvcResult result = mockMvc.perform(get("/games/" + slug(name) + "/wiki")).andExpect(status().isOk()).andReturn();

        assertThat(body(result)).contains("<html").contains("<header").contains("<footer").contains("class=\"tabs\"");
    }

    @Test
    void htmxGecmisGeriYukleme_tamSayfaDoner() throws Exception {
        String name = uniqueName("Restore");
        createPublishedGame(name);

        MvcResult result = mockMvc.perform(get("/games/" + slug(name))
                        .header("HX-Request", "true").header("HX-History-Restore-Request", "true"))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(body(result)).contains("<html").contains("<footer");
    }

    @Test
    void sekmeYanitlari_varyBasligindaHxRequestBulunur() throws Exception {
        String name = uniqueName("Vary");
        createPublishedGame(name);

        for (boolean htmx : new boolean[] {true, false}) {
            var request = get("/games/" + slug(name));
            if (htmx) {
                request = request.header("HX-Request", "true");
            }
            MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();

            assertThat(String.join(",", result.getResponse().getHeaders("Vary"))).contains("HX-Request");
        }
    }

    @Test
    void takipciSayisiSayfadaGorunur_anonimIcinGirisBaglantisiVar() throws Exception {
        String name = uniqueName("Follow");
        createPublishedGame(name);

        mockMvc.perform(get("/games/" + slug(name)))
                .andExpect(content().string(containsString("Followers: 0")))
                .andExpect(content().string(containsString("/login?next=")));
    }
}
