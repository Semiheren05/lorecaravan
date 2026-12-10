package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

/** Following games: POST follow/unfollow, HTMX fragment, CSRF and the followed-games list. */
class FollowFlowTests extends CatalogIntegrationTestBase {

    private long followers(long gameId) {
        return count("select count(*) from game_follows where game_id = ?", gameId);
    }

    @Test
    void anonimFollow_loginSayfasinaYonlendirilir() throws Exception {
        String name = uniqueName("Follow");
        long id = createPublishedGame(name);

        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(followers(id)).isZero();
    }

    @Test
    void anonimHtmxFollow_401VeHxRedirectDoner() throws Exception {
        String name = uniqueName("Follow");
        createPublishedGame(name);

        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).header("HX-Request", "true"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("HX-Redirect", "/login"));
    }

    @Test
    void kimlikliFollow_takipciSayisiBirOlurVe303ileOyunSayfasinaDoner() throws Exception {
        String name = uniqueName("Follow");
        long id = createPublishedGame(name);
        TestUser user = createActiveUser();

        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(user)))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/games/" + slug(name)));

        assertThat(followers(id)).isEqualTo(1);
        mockMvc.perform(get("/games/" + slug(name)).cookie(userCookie(user)))
                .andExpect(content().string(containsString("Followers: 1")))
                .andExpect(content().string(containsString("Unfollow")));
    }

    @Test
    void tekrarFollow_idempotentTirHalaBir() throws Exception {
        String name = uniqueName("Follow");
        long id = createPublishedGame(name);
        TestUser user = createActiveUser();

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(user)))
                    .andExpect(status().isSeeOther());
        }

        assertThat(followers(id)).isEqualTo(1);
    }

    @Test
    void unfollow_sayiyiSifirlarVeTekrariZararsizdir() throws Exception {
        String name = uniqueName("Follow");
        long id = createPublishedGame(name);
        TestUser user = createActiveUser();
        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(user)));
        assertThat(followers(id)).isEqualTo(1);

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/games/" + slug(name) + "/unfollow").with(csrf()).cookie(userCookie(user)))
                    .andExpect(status().isSeeOther());
        }

        assertThat(followers(id)).isZero();
    }

    @Test
    void takipciSayisi_kullanicilarArasindaToplanir() throws Exception {
        String name = uniqueName("Follow");
        long id = createPublishedGame(name);
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(createActiveUser())))
                    .andExpect(status().isSeeOther());
        }

        assertThat(followers(id)).isEqualTo(3);
        mockMvc.perform(get("/games/" + slug(name))).andExpect(content().string(containsString("Followers: 3")));
    }

    @Test
    void csrfOlmadanFollow_403VeKayitYok() throws Exception {
        String name = uniqueName("Follow");
        long id = createPublishedGame(name);

        mockMvc.perform(post("/games/" + slug(name) + "/follow").cookie(userCookie(createActiveUser())))
                .andExpect(status().isForbidden());

        assertThat(followers(id)).isZero();
    }

    @Test
    void csrfOlmadanUnfollow_403VeTakipKorunur() throws Exception {
        String name = uniqueName("Follow");
        long id = createPublishedGame(name);
        TestUser user = createActiveUser();
        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(user)));

        mockMvc.perform(post("/games/" + slug(name) + "/unfollow").cookie(userCookie(user)))
                .andExpect(status().isForbidden());

        assertThat(followers(id)).isEqualTo(1);
    }

    @Test
    void htmxFollow_yalnizcaButonFragmentiDoner() throws Exception {
        String name = uniqueName("Follow");
        createPublishedGame(name);
        TestUser user = createActiveUser();

        MvcResult result = mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf())
                        .header("HX-Request", "true").cookie(userCookie(user)))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(body(result)).contains("id=\"follow-box\"").contains("Followers: 1").contains("Unfollow")
                .contains("/games/" + slug(name) + "/unfollow")
                .doesNotContain("<html").doesNotContain("<body");
    }

    @Test
    void htmxUnfollow_takipEtButonunaDonenFragmentDoner() throws Exception {
        String name = uniqueName("Follow");
        createPublishedGame(name);
        TestUser user = createActiveUser();
        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(user)));

        MvcResult result = mockMvc.perform(post("/games/" + slug(name) + "/unfollow").with(csrf())
                        .header("HX-Request", "true").cookie(userCookie(user)))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(body(result)).contains("Followers: 0").contains("/games/" + slug(name) + "/follow\"")
                .doesNotContain("<html");
    }

    @Test
    void taslakOyunuNormalKullaniciTakipEdemez_404() throws Exception {
        String name = uniqueName("Draft");
        long id = createGame(slug(name), name, "DRAFT");

        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(createActiveUser())))
                .andExpect(status().isNotFound());

        assertThat(followers(id)).isZero();
    }

    @Test
    void olmayanOyunuTakipEtmek_404() throws Exception {
        mockMvc.perform(post("/games/yok-" + unique() + "/follow").with(csrf()).cookie(userCookie(createActiveUser())))
                .andExpect(status().isNotFound());
    }

    @Test
    void takipEdilenOyunlar_listedeGorunurDigerleriGorunmez() throws Exception {
        String followed = uniqueName("Followed");
        String other = uniqueName("Other");
        createPublishedGame(followed);
        createPublishedGame(other);
        TestUser user = createActiveUser();
        mockMvc.perform(post("/games/" + slug(followed) + "/follow").with(csrf()).cookie(userCookie(user)));

        mockMvc.perform(get("/me/followed-games").cookie(userCookie(user)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(followed)))
                .andExpect(content().string(not(containsString(other))));
    }

    @Test
    void takipEdilenOyunlar_baskaKullanicininTakipleriniGostermez() throws Exception {
        String name = uniqueName("Followed");
        createPublishedGame(name);
        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(createActiveUser())));

        mockMvc.perform(get("/me/followed-games").cookie(userCookie(createActiveUser())))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(name))))
                .andExpect(content().string(containsString("You do not follow any games yet.")));
    }

    @Test
    void takipEdilenOyunlarHtmxIle_yalnizcaListeFragmentiDoner() throws Exception {
        String name = uniqueName("Followed");
        createPublishedGame(name);
        TestUser user = createActiveUser();
        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(user)));

        MvcResult result = mockMvc.perform(get("/me/followed-games").header("HX-Request", "true")
                        .cookie(userCookie(user)))
                .andExpect(status().isOk()).andReturn();

        assertThat(body(result)).contains(name).doesNotContain("<html");
    }

    @Test
    void takipEdilenOyunlar_anonimIcinLoginYonlendirmesi() throws Exception {
        mockMvc.perform(get("/me/followed-games"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fme%2Ffollowed-games"));
    }

    @Test
    void yayindanKaldirilanOyun_takipListesindenGizlenir() throws Exception {
        String name = uniqueName("Hidden");
        long id = createPublishedGame(name);
        TestUser user = createActiveUser();
        mockMvc.perform(post("/games/" + slug(name) + "/follow").with(csrf()).cookie(userCookie(user)));
        jdbc.update("update games set status = 'DRAFT' where id = ?", id);

        mockMvc.perform(get("/me/followed-games").cookie(userCookie(user)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(name))));
    }
}
