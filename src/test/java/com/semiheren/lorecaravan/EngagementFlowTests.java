package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Favorites, the saved list and comments. */
class EngagementFlowTests extends BuildIntegrationTestBase {

    private Mmo game;
    private TestUser author;
    private TestUser user;
    private Cookie userCookie;
    private String title;
    private long buildId;
    private String url;

    @BeforeEach
    void setUp() {
        game = createMmo();
        author = createActiveUser();
        user = createActiveUser();
        userCookie = userCookie(user);
        title = "Engaging " + unique();
        buildId = insertBuild(game, author.id(), title);
        url = buildUrl(game, buildId, title);
    }

    private MockHttpServletRequestBuilder favorite(long id, boolean add, Cookie cookie) {
        MockHttpServletRequestBuilder request = post("/engage/build/" + id + (add ? "/favorite" : "/unfavorite"))
                .with(csrf());
        return cookie == null ? request : request.cookie(cookie);
    }

    private long favorites(TestUser who) {
        return count("select count(*) from favorites where user_id = ? and target_type = 'BUILD' and target_id = ?",
                who.id(), buildId);
    }

    private MockHttpServletRequestBuilder comment(long id, String body, Cookie cookie) {
        MockHttpServletRequestBuilder request = post("/engage/build/" + id + "/comments").with(csrf())
                .param("body", body);
        return cookie == null ? request : request.cookie(cookie);
    }

    private long insertComment(String body, Long authorId, Long parentId, String status, String age) {
        return jdbc.queryForObject(
                "insert into comments (target_type, target_id, author_id, parent_id, body, status, created_at) "
                        + "values ('BUILD', ?, ?, ?, ?, ?, now() - cast(? as interval)) returning id",
                Long.class, buildId, authorId, parentId, body, status, age);
    }

    private String commentsPage(String query) throws Exception {
        return mockMvc.perform(get("/engage/build/" + buildId + "/comments" + query)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    // ---- favorites

    @Test
    void favoriEkle_303ileSayfayaDonerVeKaydedilir() throws Exception {
        mockMvc.perform(favorite(buildId, true, userCookie))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl(url));

        assertThat(favorites(user)).isEqualTo(1);
    }

    @Test
    void favoriEkleme_idempotent_cikarmaDaIdempotent() throws Exception {
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(favorite(buildId, true, userCookie)).andExpect(status().isSeeOther());
        }
        assertThat(favorites(user)).isEqualTo(1);

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(favorite(buildId, false, userCookie)).andExpect(status().isSeeOther());
        }
        assertThat(favorites(user)).isZero();
    }

    @Test
    void favoriler_kullaniciyaOzel() throws Exception {
        TestUser other = createActiveUser();

        mockMvc.perform(favorite(buildId, true, userCookie));

        assertThat(favorites(other)).isZero();
    }

    @Test
    void anonimFavori_loginVeHtmxIcin401_csrfsizAyni403() throws Exception {
        mockMvc.perform(favorite(buildId, true, null)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(favorite(buildId, true, null).header("HX-Request", "true"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/engage/build/" + buildId + "/favorite").cookie(userCookie))
                .andExpect(status().isForbidden());
    }

    @Test
    void gorunmezIcerigiFavorilemek_404_amaCikarmakCalisir() throws Exception {
        mockMvc.perform(favorite(buildId, true, userCookie));
        jdbc.update("update builds set status = 'DELETED' where id = ?", buildId);

        mockMvc.perform(favorite(buildId, true, createFreshCookie())).andExpect(status().isNotFound());
        mockMvc.perform(favorite(buildId, false, userCookie)).andExpect(status().isSeeOther());

        assertThat(favorites(user)).isZero();
    }

    private Cookie createFreshCookie() {
        return userCookie(createActiveUser());
    }

    @Test
    void htmxFavori_oyKutusuParcasiDonerVeDugmeDegisir() throws Exception {
        mockMvc.perform(favorite(buildId, true, userCookie).header("HX-Request", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("engage-box")))
                .andExpect(content().string(containsString("Remove from saved")));
    }

    // ---- saved list

    @Test
    void kaydedilenler_baslikVeLinkleListelenir() throws Exception {
        mockMvc.perform(favorite(buildId, true, userCookie));
        long recipeId = insertRecipe(game, author.id(), "Saved recipe " + unique(), "Alchemy", game.patchId(),
                "PUBLISHED");
        mockMvc.perform(post("/engage/recipe/" + recipeId + "/favorite").with(csrf()).cookie(userCookie));

        mockMvc.perform(get("/me/saved").cookie(userCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(title)))
                .andExpect(content().string(containsString("href=\"" + url + "\"")))
                .andExpect(content().string(containsString("Saved recipe")));
    }

    @Test
    void kaydedilenler_bosKullanicidaBosMesaj_baskasininKayitlariGorunmez() throws Exception {
        mockMvc.perform(favorite(buildId, true, userCookie));

        mockMvc.perform(get("/me/saved").cookie(createFreshCookie()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You have not saved anything yet.")))
                .andExpect(content().string(not(containsString(title))));
    }

    @Test
    void silinenVeGizlenenBuild_kaydedilenlerdeGorunmez() throws Exception {
        mockMvc.perform(favorite(buildId, true, userCookie));

        jdbc.update("update builds set status = 'DELETED' where id = ?", buildId);
        mockMvc.perform(get("/me/saved").cookie(userCookie))
                .andExpect(content().string(not(containsString(title))));

        jdbc.update("update builds set status = 'HIDDEN' where id = ?", buildId);
        mockMvc.perform(get("/me/saved").cookie(userCookie))
                .andExpect(content().string(not(containsString(title))));

        jdbc.update("update builds set status = 'PUBLISHED' where id = ?", buildId);
        mockMvc.perform(get("/me/saved").cookie(userCookie))
                .andExpect(content().string(containsString(title)));
    }

    @Test
    void yayindanKalkanOyunun_buildi_kaydedilenlerdeGorunmez() throws Exception {
        mockMvc.perform(favorite(buildId, true, userCookie));
        jdbc.update("update games set status = 'DRAFT' where id = ?", game.id());

        mockMvc.perform(get("/me/saved").cookie(userCookie))
                .andExpect(content().string(not(containsString(title))));
    }

    @Test
    void kaydedilenler_anonimLoginSayfasinaYonlenir_bozukSayfaParametresi500Vermez() throws Exception {
        mockMvc.perform(get("/me/saved")).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("/login")));
        for (String page : new String[] {"abc", "-4", "99999999999999999999", ""}) {
            mockMvc.perform(get("/me/saved").param("page", page).cookie(userCookie)).andExpect(status().isOk());
        }
    }

    @Test
    void kaydedilenler_sayfalanir() throws Exception {
        for (int i = 0; i < 22; i++) {
            long id = insertBuild(game, author.id(), "Fav" + String.format("%02d", i) + unique());
            jdbc.update("insert into favorites (user_id, target_type, target_id, created_at) "
                    + "values (?, 'BUILD', ?, now() - cast(? as interval))", user.id(), id, (30 - i) + " minutes");
        }

        String first = mockMvc.perform(get("/me/saved").cookie(userCookie)).andReturn().getResponse()
                .getContentAsString();
        String second = mockMvc.perform(get("/me/saved?page=1").cookie(userCookie)).andReturn().getResponse()
                .getContentAsString();

        assertThat(first.split("<li>", -1).length - 1).isEqualTo(20);
        assertThat(second.split("<li>", -1).length - 1).isEqualTo(2);
    }

    // ---- comments: post

    @Test
    void yorumEkle_303ileSayfaYorumlarinaDonerVeMarkdownGuvenliRenderEdilir() throws Exception {
        mockMvc.perform(comment(buildId, "Hello **world** <script>alert(1)</script> [x](javascript:alert(2))",
                userCookie))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", url + "#comments"));

        assertThat(count("select count(*) from comments where target_id = ? and author_id = ?", buildId, user.id()))
                .isEqualTo(1);
        String html = commentsPage("");
        assertThat(html).contains("<strong>world</strong>").doesNotContain("<script>alert(1)")
                .doesNotContain("href=\"javascript:").contains("&lt;script&gt;");
    }

    @Test
    void yorumListesi_anonimeAcik_vePaylasilanBasliklariGosterir() throws Exception {
        insertComment("visible-comment", user.id(), null, "VISIBLE", "1 minute");

        String html = commentsPage("");

        assertThat(html).contains("visible-comment").contains(user.username()).contains("Comments (1)")
                .contains("Log in to comment");
    }

    @Test
    void yorumListesi_htmxParcasiTamSayfaDegil() throws Exception {
        insertComment("fragment-comment", user.id(), null, "VISIBLE", "1 minute");

        mockMvc.perform(get("/engage/build/" + buildId + "/comments").header("HX-Request", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("fragment-comment")))
                .andExpect(content().string(not(containsString("<html"))))
                .andExpect(header().stringValues("Vary", org.hamcrest.Matchers.hasItem("HX-Request")));
    }

    @Test
    void yorumListesi_sayfalanir_yirmiUstSeviyeYorumSayfaBasina() throws Exception {
        for (int i = 0; i < 25; i++) {
            insertComment("cmt-" + String.format("%02d", i), user.id(), null, "VISIBLE", (60 - i) + " minutes");
        }

        String first = commentsPage("");
        String second = commentsPage("?page=1");

        assertThat(first.split("class=\"comment\"", -1).length - 1).isEqualTo(20);
        assertThat(second.split("class=\"comment\"", -1).length - 1).isEqualTo(5);
        assertThat(first).contains("cmt-24").doesNotContain("cmt-00"); // newest first
        assertThat(second).contains("cmt-00");
        assertThat(first).contains("Comments (25)");
    }

    @Test
    void yorumListesi_bozukSayfaParametresi500Vermez() throws Exception {
        for (String page : new String[] {"abc", "-1", "99999999999999999999", "", "1.5"}) {
            mockMvc.perform(get("/engage/build/" + buildId + "/comments").param("page", page))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void yanit_ustYorumaBaglanir_yanitinYanitiDaUstYorumaBaglanir() throws Exception {
        long top = insertComment("top-level", author.id(), null, "VISIBLE", "10 minutes");

        mockMvc.perform(comment(buildId, "reply-one", userCookie).param("parentId", String.valueOf(top)))
                .andExpect(status().isSeeOther());
        long replyOne = jdbc.queryForObject("select id from comments where body = 'reply-one'", Long.class);
        mockMvc.perform(comment(buildId, "reply-two", userCookie).param("parentId", String.valueOf(replyOne)))
                .andExpect(status().isSeeOther());

        assertThat(count("select parent_id from comments where body = 'reply-one'")).isEqualTo(top);
        assertThat(count("select parent_id from comments where body = 'reply-two'")).isEqualTo(top);
        String html = commentsPage("");
        assertThat(html).contains("reply-one").contains("reply-two").contains("Comments (3)");
    }

    @Test
    void olmayanVeBaskaIcerigeAitUstYorum_404() throws Exception {
        mockMvc.perform(comment(buildId, "orphan reply", userCookie).param("parentId", "987654321"))
                .andExpect(status().isNotFound());

        String otherTitle = "Other " + unique();
        long otherBuild = insertBuild(game, author.id(), otherTitle);
        long foreign = jdbc.queryForObject(
                "insert into comments (target_type, target_id, author_id, body) values ('BUILD', ?, ?, 'x') returning id",
                Long.class, otherBuild, author.id());
        mockMvc.perform(comment(buildId, "cross reply", userCookie).param("parentId", String.valueOf(foreign)))
                .andExpect(status().isNotFound());

        assertThat(count("select count(*) from comments where body in ('orphan reply', 'cross reply')")).isZero();
    }

    @Test
    void bosYorum_hataMesajiGosterilirKaydedilmez() throws Exception {
        mockMvc.perform(comment(buildId, "   ", userCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The comment cannot be empty.")));

        assertThat(count("select count(*) from comments where target_id = ?", buildId)).isZero();
    }

    @Test
    void yorumUzunlukSiniri_5000Kabul_5001Red() throws Exception {
        mockMvc.perform(comment(buildId, "a".repeat(5000), userCookie)).andExpect(status().isSeeOther());
        mockMvc.perform(comment(buildId, "a".repeat(5001), userCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("at most 5000 characters")));

        assertThat(count("select count(*) from comments where target_id = ?", buildId)).isEqualTo(1);
    }

    @Test
    void htmxYorum_yorumBolumuParcasiDonerHatadaMesajlaBirlikte() throws Exception {
        mockMvc.perform(comment(buildId, "htmx comment", userCookie).header("HX-Request", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("htmx comment")))
                .andExpect(content().string(not(containsString("<html"))));
        mockMvc.perform(comment(buildId, "", userCookie).header("HX-Request", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The comment cannot be empty.")));
    }

    @Test
    void anonimYorum_loginCsrfsizYorum403() throws Exception {
        mockMvc.perform(comment(buildId, "anon", null)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(post("/engage/build/" + buildId + "/comments").param("body", "x").cookie(userCookie))
                .andExpect(status().isForbidden());

        assertThat(count("select count(*) from comments where target_id = ?", buildId)).isZero();
    }

    @Test
    void gorunmezHedefeYorumVeListe_404() throws Exception {
        long hidden = insertBuild(game, author.id(), "Hidden " + unique(), game.classId(), game.patchId(), "PVE", 0,
                "HIDDEN", "0 seconds");
        long deleted = insertBuild(game, author.id(), "Deleted " + unique(), game.classId(), game.patchId(), "PVE",
                0, "DELETED", "0 seconds");

        for (long id : new long[] {hidden, deleted, 987654321L}) {
            mockMvc.perform(comment(id, "hello", userCookie)).andExpect(status().isNotFound());
            mockMvc.perform(get("/engage/build/" + id + "/comments")).andExpect(status().isNotFound());
        }
        mockMvc.perform(get("/engage/wiki/" + buildId + "/comments")).andExpect(status().isNotFound());
    }

    @Test
    void tarifYorumu_calisir() throws Exception {
        long recipeId = insertRecipe(game, author.id(), "Commented " + unique(), "Alchemy", game.patchId(),
                "PUBLISHED");

        mockMvc.perform(post("/engage/recipe/" + recipeId + "/comments").with(csrf()).param("body", "nice recipe")
                .cookie(userCookie)).andExpect(status().isSeeOther());

        mockMvc.perform(get("/engage/recipe/" + recipeId + "/comments"))
                .andExpect(content().string(containsString("nice recipe")));
    }

    // ---- comments: edit / delete

    @Test
    void yazar_yorumunuDuzenler_editedIsaretiCikar() throws Exception {
        long id = insertComment("before", user.id(), null, "VISIBLE", "1 minute");

        mockMvc.perform(post("/comments/" + id + "/edit").with(csrf()).param("body", "after **edit**")
                .cookie(userCookie))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", url + "#comments"));

        assertThat(jdbc.queryForObject("select body from comments where id = ?", String.class, id))
                .isEqualTo("after **edit**");
        assertThat(commentsPage("")).contains("<strong>edit</strong>").contains("(edited)");
    }

    @Test
    void baskasi_yorumuDuzenleyemez_moderatorDe() throws Exception {
        long id = insertComment("mine", user.id(), null, "VISIBLE", "1 minute");

        mockMvc.perform(post("/comments/" + id + "/edit").with(csrf()).param("body", "hacked")
                .cookie(createFreshCookie())).andExpect(status().isForbidden());
        mockMvc.perform(post("/comments/" + id + "/edit").with(csrf()).param("body", "hacked")
                .cookie(cookieWithRoles(createActiveUser(), "MODERATOR"))).andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("select body from comments where id = ?", String.class, id)).isEqualTo("mine");
    }

    @Test
    void duzenlemedeBosGovde_yorumDegismez_500Yok() throws Exception {
        long id = insertComment("keep", user.id(), null, "VISIBLE", "1 minute");

        mockMvc.perform(post("/comments/" + id + "/edit").with(csrf()).param("body", " ").cookie(userCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The comment cannot be empty.")));
        mockMvc.perform(post("/comments/" + id + "/edit").with(csrf()).param("body", " ").header("HX-Request", "true")
                .cookie(userCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The comment cannot be empty.")));

        assertThat(jdbc.queryForObject("select body from comments where id = ?", String.class, id)).isEqualTo("keep");
    }

    @Test
    void olmayanYorumuDuzenleme_404_anonimLogin_csrfsiz403() throws Exception {
        long id = insertComment("x", user.id(), null, "VISIBLE", "1 minute");

        mockMvc.perform(post("/comments/987654321/edit").with(csrf()).param("body", "y").cookie(userCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/comments/" + id + "/edit").with(csrf()).param("body", "y"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/comments/" + id + "/edit").param("body", "y").cookie(userCookie))
                .andExpect(status().isForbidden());
    }

    @Test
    void yazar_yorumunuSiler_listedenKaybolur() throws Exception {
        long id = insertComment("to-delete-comment", user.id(), null, "VISIBLE", "1 minute");

        mockMvc.perform(post("/comments/" + id + "/delete").with(csrf()).cookie(userCookie))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", url + "#comments"));

        assertThat(jdbc.queryForObject("select status from comments where id = ?", String.class, id))
                .isEqualTo("DELETED");
        assertThat(commentsPage("")).doesNotContain("to-delete-comment").contains("Comments (0)");
        mockMvc.perform(post("/comments/" + id + "/delete").with(csrf()).cookie(userCookie))
                .andExpect(status().isNotFound());
    }

    @Test
    void baskasi_yorumuSilemez_moderatorVeAdminSilebilir() throws Exception {
        long mine = insertComment("kept", user.id(), null, "VISIBLE", "1 minute");

        mockMvc.perform(post("/comments/" + mine + "/delete").with(csrf()).cookie(createFreshCookie()))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("select status from comments where id = ?", String.class, mine))
                .isEqualTo("VISIBLE");

        long second = insertComment("mod-removes", user.id(), null, "VISIBLE", "1 minute");
        mockMvc.perform(post("/comments/" + second + "/delete").with(csrf())
                .cookie(cookieWithRoles(createActiveUser(), "MODERATOR"))).andExpect(status().isSeeOther());
        mockMvc.perform(post("/comments/" + mine + "/delete").with(csrf())
                .cookie(cookieWithRoles(createActiveUser(), "ADMIN"))).andExpect(status().isSeeOther());

        assertThat(count("select count(*) from comments where id in (?, ?) and status = 'DELETED'", mine, second))
                .isEqualTo(2);
    }

    @Test
    void yanitiOlanSilinmisYorum_yerTutucuOlarakKalir_yanitiOlmayanKaybolur() throws Exception {
        long top = insertComment("deleted-top-secret", user.id(), null, "DELETED", "10 minutes");
        insertComment("surviving-reply", author.id(), top, "VISIBLE", "5 minutes");
        insertComment("deleted-lonely-secret", user.id(), null, "DELETED", "4 minutes");

        String html = commentsPage("");

        assertThat(html).contains("This comment was deleted.").contains("surviving-reply")
                .doesNotContain("deleted-top-secret").doesNotContain("deleted-lonely-secret");
    }

    @Test
    void gizlenmisYorumGosterilmez() throws Exception {
        insertComment("hidden-comment-text", user.id(), null, "HIDDEN", "1 minute");

        assertThat(commentsPage("")).doesNotContain("hidden-comment-text").contains("Comments (0)");
    }

    @Test
    void yazarinHesabiSilinmisYorum_hataVermezVeSilinmisKullaniciGosterilir() throws Exception {
        insertComment("ghost-comment", null, null, "VISIBLE", "1 minute");

        assertThat(commentsPage("")).contains("ghost-comment").contains("Deleted user");
    }

    @Test
    void yorumSahibiYorumListesindeDuzenleVeSilFormlariniGorur_baskasiGormez() throws Exception {
        long id = insertComment("own-comment", user.id(), null, "VISIBLE", "1 minute");

        mockMvc.perform(get("/engage/build/" + buildId + "/comments").cookie(userCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/comments/" + id + "/edit")))
                .andExpect(content().string(containsString("/comments/" + id + "/delete")));
        mockMvc.perform(get("/engage/build/" + buildId + "/comments").cookie(createFreshCookie()))
                .andExpect(content().string(not(containsString("/comments/" + id + "/edit"))));
    }

    @Test
    void detaySayfasi_yorumlariHtmxIleYukler() throws Exception {
        mockMvc.perform(get(url))
                .andExpect(content().string(containsString("/engage/build/" + buildId + "/comments")));
    }

    // ---- review fixes

    @Test
    void yazarinHtmxFavorisi_kutuda_oyDugmeleriYok() throws Exception {
        Cookie authorCookie = userCookie(author);

        mockMvc.perform(favorite(buildId, true, authorCookie).header("HX-Request", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("engage-box")))
                .andExpect(content().string(containsString("You cannot vote on your own content.")))
                .andExpect(content().string(not(containsString("/vote?value=1"))));
        mockMvc.perform(favorite(buildId, false, authorCookie).header("HX-Request", "true"))
                .andExpect(content().string(not(containsString("/vote?value=1"))));
        mockMvc.perform(favorite(buildId, true, userCookie).header("HX-Request", "true"))
                .andExpect(content().string(containsString("/vote?value=1")));
    }

    @Test
    void gorunmezOgeler_kaydedilenlerdeUnavailableOlarakKalir_sayfalamaTutarli_kaldirilabilir() throws Exception {
        mockMvc.perform(favorite(buildId, true, userCookie));
        jdbc.update("update builds set status = 'DELETED' where id = ?", buildId);

        String html = mockMvc.perform(get("/me/saved").cookie(userCookie)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("No longer available").contains("/engage/build/" + buildId + "/unfavorite")
                .contains(">Remove<").doesNotContain(title).doesNotContain("href=\"" + url + "\"");
        assertThat(html.split("<li>", -1).length - 1).isEqualTo(1);

        mockMvc.perform(post("/engage/build/" + buildId + "/unfavorite").param("from", "saved").with(csrf())
                .cookie(userCookie))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/me/saved"));
        assertThat(favorites(user)).isZero();
        mockMvc.perform(get("/me/saved").cookie(userCookie))
                .andExpect(content().string(containsString("You have not saved anything yet.")));
    }

    @Test
    void gorunmezHedefte_yazarYorumuDuzenleyipSilemez_moderatorSilebilir() throws Exception {
        long id = insertComment("orphan", user.id(), null, "VISIBLE", "1 minute");
        jdbc.update("update builds set status = 'HIDDEN' where id = ?", buildId);

        mockMvc.perform(post("/comments/" + id + "/edit").with(csrf()).param("body", "x").cookie(userCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/comments/" + id + "/delete").with(csrf()).cookie(userCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/comments/" + id + "/delete").with(csrf()).header("HX-Request", "true")
                .cookie(cookieWithRoles(createActiveUser(), "MODERATOR")))
                .andExpect(status().isOk())
                .andExpect(header().string("HX-Refresh", "true"));

        assertThat(jdbc.queryForObject("select status from comments where id = ?", String.class, id))
                .isEqualTo("DELETED");
    }
}
