package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Admin patch management. */
class AdminPatchFlowTests extends CatalogIntegrationTestBase {

    private Cookie admin;
    private long gameId;

    @BeforeEach
    void setUp() {
        admin = adminCookie(createAdmin());
        gameId = createGame("patch-" + unique(), "Patch game", "PUBLISHED", true, null);
    }

    private MockHttpServletRequestBuilder add(String version, String title, String date) {
        MockHttpServletRequestBuilder request = post("/admin/games/" + gameId + "/patches").with(csrf()).cookie(admin)
                .param("version", version).param("releasedAt", date);
        if (title != null) {
            request.param("title", title);
        }
        return request;
    }

    private long patches() {
        return count("select count(*) from game_patches where game_id = ?", gameId);
    }

    @Test
    void yamaEkleme_kaydedilirVeListedeGorunur() throws Exception {
        mockMvc.perform(add(" 1.2.3 ", "Big update", "2025-03-04"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/games/" + gameId + "/patches"));

        assertThat(jdbc.queryForObject("select version from game_patches where game_id = ?", String.class, gameId))
                .isEqualTo("1.2.3");
        mockMvc.perform(get("/admin/games/" + gameId + "/patches").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1.2.3")))
                .andExpect(content().string(containsString("Big update")))
                .andExpect(content().string(containsString("2025-03-04")));
    }

    @Test
    void basliksizYama_kabulEdilir() throws Exception {
        mockMvc.perform(add("1.0", null, "2025-01-01")).andExpect(status().is3xxRedirection());

        assertThat(count("select count(*) from game_patches where game_id = ? and title is null", gameId)).isEqualTo(1);
    }

    @Test
    void ayniVersiyonTekrar_formHatasiVerirVeIkinciKayitOlmaz() throws Exception {
        mockMvc.perform(add("1.0", null, "2025-01-01")).andExpect(status().is3xxRedirection());

        mockMvc.perform(add("1.0", "again", "2025-02-02"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This game already has a patch with this version.")));

        assertThat(patches()).isEqualTo(1);
    }

    @Test
    void ayniVersiyonBaskaOyunda_serbesttir() throws Exception {
        long other = createGame("other-" + unique(), "Other game", "PUBLISHED");
        addPatch(other, "1.0", java.time.LocalDate.of(2024, 1, 1));

        mockMvc.perform(add("1.0", null, "2025-01-01")).andExpect(status().is3xxRedirection());

        assertThat(patches()).isEqualTo(1);
    }

    @Test
    void bosVersiyonVeEksikTarih_formHatasiVerir() throws Exception {
        mockMvc.perform(post("/admin/games/" + gameId + "/patches").with(csrf()).cookie(admin).param("version", " "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This field is required.")));

        assertThat(patches()).isZero();
    }

    @Test
    void kirkKarakterdenUzunVersiyon_formHatasiVerir() throws Exception {
        mockMvc.perform(add("v".repeat(41), null, "2025-01-01"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Version must be at most 40 characters long.")));

        mockMvc.perform(add("v".repeat(40), null, "2025-01-01")).andExpect(status().is3xxRedirection());
        assertThat(patches()).isEqualTo(1);
    }

    @Test
    void bozukTarih_500Vermez() throws Exception {
        MvcResult result = mockMvc.perform(add("9.9", null, "abc")).andReturn();

        assertThat(result.getResponse().getStatus()).isLessThan(500);
        assertThat(patches()).isZero();
    }

    @Test
    void yamaSilme_kaydiKaldirir() throws Exception {
        mockMvc.perform(add("1.0", null, "2025-01-01"));
        long patchId = jdbc.queryForObject("select id from game_patches where game_id = ?", Long.class, gameId);

        mockMvc.perform(post("/admin/games/" + gameId + "/patches/" + patchId + "/delete").with(csrf()).cookie(admin))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/games/" + gameId + "/patches"));

        assertThat(patches()).isZero();
    }

    @Test
    void silinenVersiyon_yenidenEklenebilir() throws Exception {
        mockMvc.perform(add("1.0", null, "2025-01-01"));
        long patchId = jdbc.queryForObject("select id from game_patches where game_id = ?", Long.class, gameId);
        mockMvc.perform(post("/admin/games/" + gameId + "/patches/" + patchId + "/delete").with(csrf()).cookie(admin));

        mockMvc.perform(add("1.0", null, "2025-05-05")).andExpect(status().is3xxRedirection());

        assertThat(patches()).isEqualTo(1);
    }

    @Test
    void baskaOyununYamasiBuOyunUzerindenSilinemez_404() throws Exception {
        long other = createGame("other-" + unique(), "Other game", "PUBLISHED");
        addPatch(other, "1.0", java.time.LocalDate.of(2024, 1, 1));
        long otherPatch = jdbc.queryForObject("select id from game_patches where game_id = ?", Long.class, other);

        mockMvc.perform(post("/admin/games/" + gameId + "/patches/" + otherPatch + "/delete").with(csrf()).cookie(admin))
                .andExpect(status().isNotFound());

        assertThat(count("select count(*) from game_patches where game_id = ?", other)).isEqualTo(1);
    }

    @Test
    void olmayanYamayiSilmek_404() throws Exception {
        mockMvc.perform(post("/admin/games/" + gameId + "/patches/999999999/delete").with(csrf()).cookie(admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void olmayanOyununYamalari_404() throws Exception {
        mockMvc.perform(get("/admin/games/999999999/patches").cookie(admin)).andExpect(status().isNotFound());
    }

    @Test
    void normalKullanici_yamaSayfasinaVeIslemlerineErisemez() throws Exception {
        Cookie user = userCookie(createActiveUser());

        mockMvc.perform(get("/admin/games/" + gameId + "/patches").cookie(user)).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/games/" + gameId + "/patches").with(csrf()).cookie(user)
                        .param("version", "1").param("releasedAt", "2025-01-01"))
                .andExpect(status().isForbidden());

        assertThat(patches()).isZero();
    }

    @Test
    void anonim_yamaSayfasinda_loginYonlendirmesi() throws Exception {
        mockMvc.perform(get("/admin/games/" + gameId + "/patches")).andExpect(status().is3xxRedirection());
    }

    @Test
    void eklenenYama_oyunSayfasindaGuncelYamaOlarakGorunur() throws Exception {
        mockMvc.perform(add("7.7", null, "2025-07-07")).andExpect(status().is3xxRedirection());
        String slug = jdbc.queryForObject("select slug from games where id = ?", String.class, gameId);

        mockMvc.perform(get("/games/" + slug))
                .andExpect(content().string(containsString("Current patch: 7.7 (2025-07-07)")));
    }
}
