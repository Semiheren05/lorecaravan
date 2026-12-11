package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** /u/{username}/builds and /markdown/preview. */
class ProfileAndPreviewTests extends BuildIntegrationTestBase {

    private Mmo game;
    private TestUser author;

    @BeforeEach
    void setUp() {
        game = createMmo();
        author = createActiveUser();
    }

    private String builds(String username, boolean htmx) throws Exception {
        var request = get("/u/" + username + "/builds");
        if (htmx) {
            request.header("HX-Request", "true");
        }
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void profilBuildleri_sadeceOKullanicininGorunurBuildleriniListeler() throws Exception {
        TestUser other = createActiveUser();
        String mine = "MineBuild" + unique();
        String deleted = "DeletedBuild" + unique();
        String hidden = "HiddenBuild" + unique();
        String theirs = "TheirBuild" + unique();
        insertBuild(game, author.id(), mine);
        insertBuild(game, author.id(), deleted, game.classId(), game.patchId(), "PVE", 0, "DELETED", "0 seconds");
        insertBuild(game, author.id(), hidden, game.classId(), game.patchId(), "PVE", 0, "HIDDEN", "0 seconds");
        insertBuild(game, other.id(), theirs);

        String html = builds(author.username(), false);

        assertThat(html).contains(mine).contains("Published builds: 1").doesNotContain(deleted)
                .doesNotContain(hidden).doesNotContain(theirs).contains(game.name());
    }

    @Test
    void profilBuildleri_baglantiDetaySayfasinaGider() throws Exception {
        String title = "Linked" + unique();
        long id = insertBuild(game, author.id(), title);

        assertThat(builds(author.username(), false)).contains("href=\"" + buildUrl(game, id, title) + "\"");
    }

    @Test
    void profilBuildleri_bosKullanici_bosMesaj() throws Exception {
        assertThat(builds(author.username(), false)).contains("No builds yet.");
    }

    @Test
    void profilBuildleri_enFazlaOnKayitGosterir_toplamTamdir() throws Exception {
        for (int i = 0; i < 12; i++) {
            insertBuild(game, author.id(), "Many" + i + unique());
        }

        String html = builds(author.username(), true);

        assertThat(html).contains("Published builds: 12");
        assertThat(html.split("<li>", -1).length - 1).isEqualTo(10);
    }

    @Test
    void profilBuildleri_htmxParcasiTamSayfaDegil_vary() throws Exception {
        insertBuild(game, author.id(), "Frag" + unique());

        assertThat(builds(author.username(), true)).doesNotContain("<html");
        assertThat(builds(author.username(), false)).contains("<html");
        mockMvc.perform(get("/u/" + author.username() + "/builds").header("HX-Request", "true"))
                .andExpect(header().stringValues("Vary", org.hamcrest.Matchers.hasItem("HX-Request")));
    }

    @Test
    void profilBuildleri_anonimeAcik_kullaniciAdiBuyukKucukHarfeDuyarsiz() throws Exception {
        String title = "Case" + unique();
        insertBuild(game, author.id(), title);

        assertThat(builds(author.username().toUpperCase(), false)).contains(title);
    }

    @Test
    void profilBuildleri_olmayanKullanici404() throws Exception {
        mockMvc.perform(get("/u/yok" + unique() + "/builds")).andExpect(status().isNotFound());
    }

    @Test
    void profilBuildleri_yayindanKalkanOyununBuildiGorunmez() throws Exception {
        String title = "Unpublished" + unique();
        insertBuild(game, author.id(), title);
        jdbc.update("update games set status = 'DRAFT' where id = ?", game.id());

        assertThat(builds(author.username(), false)).doesNotContain(title);
    }

    @Test
    void profilSayfasi_buildlerBolumunuHtmxIleYukler() throws Exception {
        mockMvc.perform(get("/u/" + author.username()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/u/" + author.username() + "/builds")));
    }

    // ---- markdown preview

    @Test
    void onizleme_anonim_loginSayfasinaYonlendirilir() throws Exception {
        mockMvc.perform(post("/markdown/preview").with(csrf()).param("descriptionMd", "**x**"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/markdown/preview").with(csrf()).header("HX-Request", "true")
                .param("descriptionMd", "**x**")).andExpect(status().isUnauthorized());
    }

    @Test
    void onizleme_csrfOlmadan403() throws Exception {
        mockMvc.perform(post("/markdown/preview").cookie(userCookie(author)).param("descriptionMd", "**x**"))
                .andExpect(status().isForbidden());
    }

    @Test
    void onizleme_kimlikVeCsrfIle_markdownRenderEdilir_xssTemizlenir() throws Exception {
        Cookie cookie = userCookie(author);

        mockMvc.perform(post("/markdown/preview").with(csrf()).cookie(cookie).param("descriptionMd", "**bold**"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<strong>bold</strong>")))
                .andExpect(content().string(not(containsString("<html"))));
        String html = mockMvc.perform(post("/markdown/preview").with(csrf()).cookie(cookie)
                .param("descriptionMd", "<script>alert(1)</script>[a](javascript:alert(2))<img src=x onerror=alert(3)>"))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).doesNotContain("<script>alert").doesNotContain("href=\"javascript:")
                .doesNotContain("<img").contains("&lt;script&gt;");
    }

    @Test
    void onizleme_stepsMdAlaniDaCalisir_bosGirdiHataVermez() throws Exception {
        Cookie cookie = userCookie(author);

        mockMvc.perform(post("/markdown/preview").with(csrf()).cookie(cookie).param("stepsMd", "1. *step*"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("<em>step</em>")));
        mockMvc.perform(post("/markdown/preview").with(csrf()).cookie(cookie)).andExpect(status().isOk());
        mockMvc.perform(post("/markdown/preview").with(csrf()).cookie(cookie).param("descriptionMd", ""))
                .andExpect(status().isOk());
    }

    @Test
    void onizleme_uzunlukSiniriKesilir() throws Exception {
        String html = mockMvc.perform(post("/markdown/preview").with(csrf()).cookie(userCookie(author))
                .param("descriptionMd", "a".repeat(20000) + "ZZTAIL")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();

        assertThat(html).doesNotContain("ZZTAIL");
    }

    @Test
    void profil_taslakOyundakiVeMmorpgIsaretiKalkanOyundakiBuildler_listedeVeSayimdaYok() throws Exception {
        String visible = "Visible" + unique();
        String inDraft = "InDraft" + unique();
        String inNonMmo = "InNonMmo" + unique();
        insertBuild(game, author.id(), visible);
        Mmo draftGame = createMmo();
        insertBuild(draftGame, author.id(), inDraft);
        jdbc.update("update games set status = 'DRAFT' where id = ?", draftGame.id());
        Mmo nonMmo = createMmo();
        insertBuild(nonMmo, author.id(), inNonMmo);
        jdbc.update("update games set is_mmorpg = false where id = ?", nonMmo.id());

        String html = builds(author.username(), false);

        assertThat(html).contains(visible).contains("Published builds: 1").doesNotContain(inDraft)
                .doesNotContain(inNonMmo);
    }

    @Test
    void profil_sadeceGizliOyunlardaBuildiOlanKullanici_sifirGosterir() throws Exception {
        Mmo hidden = createMmo();
        insertBuild(hidden, author.id(), "Secret" + unique());
        jdbc.update("update games set status = 'DRAFT' where id = ?", hidden.id());
        jdbc.update("update games set status = 'DRAFT' where id = ?", game.id());

        assertThat(builds(author.username(), false)).contains("No builds yet.").doesNotContain("Published builds");
    }

    @Test
    void profil_sinirliSayida_gizliOyunBuildleriGorunurOlanlariKaydirmaz() throws Exception {
        Mmo hidden = createMmo();
        for (int i = 0; i < 12; i++) {
            insertBuild(hidden, author.id(), "Hid" + i + unique());
        }
        jdbc.update("update games set status = 'DRAFT' where id = ?", hidden.id());
        String older = "OlderVisible" + unique();
        insertBuild(game, author.id(), older, game.classId(), game.patchId(), "PVE", 0, "PUBLISHED", "5 days");

        assertThat(builds(author.username(), false)).contains(older).contains("Warrior");
    }
}
