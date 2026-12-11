package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Who sees which wiki page: public pages, drafts, pending and deleted pages, HTMX fragment. */
class WikiVisibilityTests extends WikiIntegrationTestBase {

    private Wiki wiki;
    private TestUser author;
    private TestUser other;

    @BeforeEach
    void setUp() {
        wiki = createWiki();
        author = createActiveUser();
        other = createActiveUser();
    }

    @Test
    void wikiAnasayfasi_anonimeAcik_yayindakiSayfalariListeler() throws Exception {
        publishedPage(wiki, "hero", "Hero Page", "Hello", author.id());

        mockMvc.perform(get(wiki.url())).andExpect(status().isOk());
        assertThat(getBody(wiki.url(), null)).contains("Hero Page").contains(wiki.name());
    }

    @Test
    void yayindakiSayfa_anonimeAcik_icerikGorunur() throws Exception {
        publishedPage(wiki, "hero", "Hero Page", "Some **bold** words", author.id());

        mockMvc.perform(get(wiki.pageUrl("hero"))).andExpect(status().isOk());
        assertThat(getBody(wiki.pageUrl("hero"), null)).contains("<strong>bold</strong>").contains("Hero Page");
    }

    @Test
    void taslakOyunda_wikiVeSayfa_404() throws Exception {
        long draft = createGame("draft-" + unique(), "Draft Game", "DRAFT");
        Wiki draftWiki = new Wiki(draft, jdbc.queryForObject("select slug from games where id = ?", String.class, draft),
                "Draft Game");
        publishedPage(draftWiki, "hero", "Hero", "x", author.id());

        mockMvc.perform(get(draftWiki.url())).andExpect(status().isNotFound());
        mockMvc.perform(get(draftWiki.pageUrl("hero"))).andExpect(status().isNotFound());
        mockMvc.perform(get(draftWiki.pageUrl("hero") + "/history")).andExpect(status().isNotFound());
    }

    @Test
    void olmayanOyun_404() throws Exception {
        mockMvc.perform(get("/games/no-such-game-" + unique() + "/wiki")).andExpect(status().isNotFound());
    }

    @Test
    void olmayanSayfa_404() throws Exception {
        mockMvc.perform(get(wiki.pageUrl("missing"))).andExpect(status().isNotFound());
    }

    @Test
    void bekleyenYeniSayfa_yalnizYazarVeReviewerGorur() throws Exception {
        pendingPage(wiki, "draft-page", "Waiting Page", "secret text", author.id());
        String url = wiki.pageUrl("draft-page");

        mockMvc.perform(get(url).cookie(userCookie(author))).andExpect(status().isOk());
        mockMvc.perform(get(url).cookie(editorCookie(other))).andExpect(status().isOk());
        mockMvc.perform(get(url).cookie(moderatorCookie(other))).andExpect(status().isOk());
        mockMvc.perform(get(url).cookie(adminRoleCookie(other))).andExpect(status().isOk());
        mockMvc.perform(get(url).cookie(userCookie(other))).andExpect(status().isNotFound());
        mockMvc.perform(get(url)).andExpect(status().isNotFound());
    }

    @Test
    void bekleyenYeniSayfa_yazarBeklemeUyarisiniGorur() throws Exception {
        pendingPage(wiki, "draft-page", "Waiting Page", "secret text", author.id());

        assertThat(getBody(wiki.pageUrl("draft-page"), userCookie(author)))
                .contains("This page is waiting for review").contains("secret text");
    }

    @Test
    void bekleyenYeniSayfa_listedeVeAramadaGorunmez() throws Exception {
        pendingPage(wiki, "draft-page", "Waiting Page", "secret text", author.id());

        assertThat(getBody(wiki.url(), userCookie(author))).doesNotContain("Waiting Page");
        assertThat(getBody(wiki.url() + "?q=waiting", null)).doesNotContain("Waiting Page");
    }

    @Test
    void silinmisSayfa_herkesIcin404_adminDahil() throws Exception {
        long id = insertPage(wiki, "gone", "Gone", "DELETED", false);
        long rev = insertRevision(id, author.id(), null, "Gone", "text", "APPROVED");
        setCurrent(id, rev);

        mockMvc.perform(get(wiki.pageUrl("gone"))).andExpect(status().isNotFound());
        mockMvc.perform(get(wiki.pageUrl("gone")).cookie(adminRoleCookie(other))).andExpect(status().isNotFound());
        mockMvc.perform(get(wiki.pageUrl("gone") + "/history").cookie(adminRoleCookie(other)))
                .andExpect(status().isNotFound());
        assertThat(getBody(wiki.url(), null)).doesNotContain(">Gone<");
    }

    @Test
    void htmxIstegi_yalnizSekmeParcasiniDoner_tamSayfaTamdir() throws Exception {
        publishedPage(wiki, "hero", "Hero Page", "Hello", author.id());

        String full = getBody(wiki.url(), null);
        String fragment = mockMvc.perform(get(wiki.url()).header("HX-Request", "true")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(full).contains("<html").contains("Hero Page");
        assertThat(fragment).contains("Hero Page").doesNotContain("<html").doesNotContain("<header");
    }

    @Test
    void htmxFragment_varyBasligiVar() throws Exception {
        assertThat(mockMvc.perform(get(wiki.url()).header("HX-Request", "true")).andReturn().getResponse()
                .getHeaders("Vary")).anyMatch(v -> v.contains("HX-Request"));
    }

    @Test
    void bilinmeyenNoticeDegeri_yoksayilir() throws Exception {
        publishedPage(wiki, "hero", "Hero Page", "Hello", author.id());

        assertThat(getBody(wiki.pageUrl("hero") + "?notice=<script>alert(1)</script>", null))
                .doesNotContain("<script>alert(1)");
        assertThat(getBody(wiki.pageUrl("hero") + "?notice=published", null)).contains("Saved and published.");
    }

    @Test
    void sayfaBasligindakiHtml_kacirilir() throws Exception {
        publishedPage(wiki, "xss", "<script>alert(2)</script>", "body", author.id());

        assertThat(getBody(wiki.pageUrl("xss"), null)).doesNotContain("<script>alert(2)");
        assertThat(getBody(wiki.url(), null)).doesNotContain("<script>alert(2)");
    }

    @Test
    void kullaniciCerezSizAnonim_pendingRevizyonuOlanYayinSayfasiniNormalGorur() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero Page", "Public text", author.id());
        pendingRevision(page, other.id(), page.revisionId(), "Hero Page", "Pending text");
        Cookie none = null;

        assertThat(getBody(wiki.pageUrl("hero"), none)).contains("Public text").doesNotContain("Pending text");
    }
}
