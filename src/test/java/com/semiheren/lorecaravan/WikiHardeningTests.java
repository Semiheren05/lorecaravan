package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.semiheren.lorecaravan.account.internal.service.AdminUserService;
import com.semiheren.lorecaravan.catalog.internal.service.AdminGameService;
import com.semiheren.lorecaravan.wiki.internal.service.WikiEditService;
import com.semiheren.lorecaravan.wiki.internal.service.WikiQueryService;

/**
 * Regression tests of the wiki hardening round: review race (version), re-creation of deleted pages, locked pages,
 * role checks, rate limit of in-place updates, NUL characters and the visibility of pending pages.
 */
class WikiHardeningTests extends WikiIntegrationTestBase {

    @Autowired WikiQueryService wikiQueryService;
    @Autowired AdminUserService adminUserService;
    @Autowired AdminGameService adminGameService;

    private Wiki wiki;
    private TestUser author;
    private TestUser editor;
    private Cookie authorCookie;
    private Cookie editorCookie;

    @BeforeEach
    void setUp() {
        wiki = createWiki();
        author = createActiveUser();
        editor = createActiveUser();
        authorCookie = userCookie(author);
        editorCookie = editorCookie(editor);
    }

    private MockHttpServletRequestBuilder approve(long revisionId, Cookie cookie, Integer version) {
        MockHttpServletRequestBuilder request = postAs("/wiki/queue/" + revisionId + "/approve", cookie);
        return version == null ? request : request.param("version", String.valueOf(version));
    }

    private MockHttpServletRequestBuilder reject(long revisionId, Cookie cookie, Integer version) {
        MockHttpServletRequestBuilder request = postAs("/wiki/queue/" + revisionId + "/reject", cookie)
                .param("rejectReason", "OTHER");
        return version == null ? request : request.param("version", String.valueOf(version));
    }

    private String titleOf(long pageId) {
        return jdbc.queryForObject("select title from wiki_pages where id = ?", String.class, pageId);
    }

    private long livePageId(String slug) {
        return count("select id from wiki_pages where game_id = ? and slug = ? and status <> 'DELETED'",
                wiki.gameId(), slug);
    }

    // ---- 1. approval race: the reviewed text is the approved text

    @Test
    void incelemeAcikkenYazarDegistirir_eskiVersionIleOnayReddedilir_sayfaDegismez() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "original", editor.id());
        long revision = pendingRevision(page, author.id(), page.revisionId(), "Hero", "proposal v0");

        assertThat(getBody("/wiki/queue/" + revision, editorCookie)).contains("name=\"version\" value=\"0\"");
        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", authorCookie, "Hero Renamed",
                "proposal v1 [[Category:Fresh]]")).andExpect(status().is3xxRedirection());
        assertThat(versionOf(revision)).isEqualTo(1);

        mockMvc.perform(approve(revision, editorCookie, 0)).andExpect(redirectedUrl("/wiki/queue?notice=changed"));

        assertThat(revisionStatus(revision)).isEqualTo("PENDING");
        assertThat(currentRevisionOf(page.id())).isEqualTo(page.revisionId());
        assertThat(titleOf(page.id())).isEqualTo("Hero");
        assertThat(categorySlugs(page.id())).isEmpty();
        assertThat(getBody("/wiki/queue?notice=changed", editorCookie)).contains("changed this edit");
        assertThat(getBody("/wiki/queue/" + revision, editorCookie)).contains("name=\"version\" value=\"1\"");
    }

    @Test
    void yeniVersionIleOnay_yeniIcerikYayinlanir_baslikVeKategoriTutarli() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "original", editor.id());
        long revision = pendingRevision(page, author.id(), page.revisionId(), "Hero", "proposal v0");
        long before = reputationOf(author);
        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", authorCookie, "Hero Renamed",
                "proposal v1 [[Category:Fresh]]")).andExpect(status().is3xxRedirection());

        mockMvc.perform(approve(revision, editorCookie, 1)).andExpect(redirectedUrl("/wiki/queue?notice=approved"));

        assertThat(revisionStatus(revision)).isEqualTo("APPROVED");
        assertThat(currentRevisionOf(page.id())).isEqualTo(revision);
        assertThat(titleOf(page.id())).isEqualTo("Hero Renamed");
        assertThat(categorySlugs(page.id())).containsExactly("fresh");
        assertThat(jdbc.queryForObject("select content_md from wiki_revisions where id = ?", String.class, revision))
                .contains("proposal v1");
        assertThat(reputationOf(author)).isEqualTo(before + 2);
    }

    @Test
    void versionOlmadanOnayVeRed_changedBildirimi_revizyonDegismez() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "original", editor.id());
        long revision = pendingRevision(page, author.id(), page.revisionId(), "Hero", "proposal");

        mockMvc.perform(approve(revision, editorCookie, null)).andExpect(redirectedUrl("/wiki/queue?notice=changed"));
        mockMvc.perform(reject(revision, editorCookie, null)).andExpect(redirectedUrl("/wiki/queue?notice=changed"));

        assertThat(revisionStatus(revision)).isEqualTo("PENDING");
        assertThat(currentRevisionOf(page.id())).isEqualTo(page.revisionId());
    }

    @Test
    void bayatVersionIleRed_reddedilmez_guncelVersionIleReddedilir() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "original", editor.id());
        long revision = pendingRevision(page, author.id(), page.revisionId(), "Hero", "proposal v0");
        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", authorCookie, "Hero", "proposal v1"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(reject(revision, editorCookie, 0)).andExpect(redirectedUrl("/wiki/queue?notice=changed"));
        assertThat(revisionStatus(revision)).isEqualTo("PENDING");

        mockMvc.perform(reject(revision, editorCookie, 1)).andExpect(redirectedUrl("/wiki/queue?notice=rejected"));
        assertThat(revisionStatus(revision)).isEqualTo("REJECTED");
    }

    // ---- 2. deleted pages stay deleted when the title is used again

    @Test
    void silVeAyniBaslikla_yenidenOlustur_eskiRevizyonlarYeniSayfadaYok() throws Exception {
        Page old = publishedPage(wiki, "hero", "Hero", "old content", editor.id());
        long oldSecond = approvedRevision(old, editor.id(), "Hero", "old content v2");
        long oldPending = pendingRevision(old, author.id(), oldSecond, "Hero", "old pending proposal");
        TestUser mod = createActiveUser();

        mockMvc.perform(postAs(wiki.pageUrl("hero") + "/delete", moderatorCookie(mod)))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(wikiForm(wiki.url() + "/new", editorCookie, "Hero", "brand new content"))
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/hero?notice=published"));

        long fresh = livePageId("hero");
        assertThat(fresh).isNotEqualTo(old.id());
        assertThat(pageStatus(old.id())).isEqualTo("DELETED");
        assertThat(revisionCount(fresh)).isEqualTo(1);
        long freshRevision = currentRevisionOf(fresh);
        String history = getBody(wiki.pageUrl("hero") + "/history", null);
        assertThat(history).contains("/revisions/" + freshRevision)
                .doesNotContain("/revisions/" + old.revisionId()).doesNotContain("/revisions/" + oldSecond)
                .doesNotContain("/revisions/" + oldPending);
        String page = getBody(wiki.pageUrl("hero"), null);
        assertThat(page).contains("brand new content").doesNotContain("old content");
        mockMvc.perform(get(wiki.pageUrl("hero") + "/revisions/" + oldSecond)).andExpect(status().isNotFound());
        mockMvc.perform(get(wiki.pageUrl("hero") + "/diff").param("from", String.valueOf(oldSecond))
                .param("to", String.valueOf(freshRevision))).andExpect(status().isNotFound());
        mockMvc.perform(postAs(wiki.pageUrl("hero") + "/revert/" + oldSecond, moderatorCookie(mod)))
                .andExpect(status().isNotFound());
        assertThat(currentRevisionOf(fresh)).isEqualTo(freshRevision);
    }

    @Test
    void silinenSayfaninBekleyenRevizyonu_reddedilir_kuyrukta_yok_onaylanamaz() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "original", editor.id());
        long pending = pendingRevision(page, author.id(), page.revisionId(), "Hero", "proposal");
        assertThat(getBody("/wiki/queue", editorCookie)).contains("/wiki/queue/" + pending);

        mockMvc.perform(postAs(wiki.pageUrl("hero") + "/delete", moderatorCookie(createActiveUser())))
                .andExpect(status().is3xxRedirection());

        assertThat(revisionStatus(pending)).isEqualTo("REJECTED");
        assertThat(jdbc.queryForObject("select reject_reason from wiki_revisions where id = ?", String.class, pending))
                .isEqualTo("OTHER");
        assertThat(jdbc.queryForObject("select review_note from wiki_revisions where id = ?", String.class, pending))
                .isEqualTo("page deleted");
        assertThat(getBody("/wiki/queue", editorCookie)).doesNotContain("/wiki/queue/" + pending);
        mockMvc.perform(approve(pending, editorCookie, 0)).andExpect(redirectedUrl("/wiki/queue?notice=reviewed"));
        assertThat(revisionStatus(pending)).isEqualTo("REJECTED");
        assertThat(pageStatus(page.id())).isEqualTo("DELETED");
        assertThat(currentRevisionOf(page.id())).isEqualTo(page.revisionId());
    }

    @Test
    void yeniSayfaReddiyleSilinir_ayniBaslikYenidenAcilir_eskiYazarYeniSayfayiGoremez() throws Exception {
        TestUser other = createActiveUser();
        mockMvc.perform(wikiForm(wiki.url() + "/new", authorCookie, "Lore Page", "first try"))
                .andExpect(status().is3xxRedirection());
        long first = livePageId("lore-page");
        long firstRevision = count("select id from wiki_revisions where page_id = ?", first);
        mockMvc.perform(reject(firstRevision, editorCookie, 0)).andExpect(redirectedUrl("/wiki/queue?notice=rejected"));
        assertThat(pageStatus(first)).isEqualTo("DELETED");

        mockMvc.perform(wikiForm(wiki.url() + "/new", userCookie(other), "Lore Page", "second try"))
                .andExpect(status().is3xxRedirection());

        long second = livePageId("lore-page");
        assertThat(second).isNotEqualTo(first);
        assertThat(pageStatus(second)).isEqualTo("PENDING");
        assertThat(revisionStatus(firstRevision)).isEqualTo("REJECTED");
        // the first author wrote a revision of the deleted page only
        assertThat(getStatus(wiki.pageUrl("lore-page"), authorCookie)).isEqualTo(404);
        assertThat(getStatus(wiki.pageUrl("lore-page") + "/history", authorCookie)).isEqualTo(404);
        assertThat(getStatus(wiki.pageUrl("lore-page") + "/edit", authorCookie)).isEqualTo(404);
        assertThat(getStatus(wiki.pageUrl("lore-page"), userCookie(other))).isEqualTo(200);
        assertThat(getStatus(wiki.pageUrl("lore-page"), editorCookie)).isEqualTo(200);
    }

    // ---- 3. locked pages

    @Test
    void kilitliSayfadaUyeDuzenlemesi_editorOnaylayamazReddedemez_moderatorYapar() throws Exception {
        long pageId = insertPage(wiki, "locked", "Locked", "PUBLISHED", true);
        long base = insertRevision(pageId, editor.id(), null, "Locked", "original", "APPROVED");
        setCurrent(pageId, base);
        long pending = pendingRevision(new Page(pageId, "locked", base), author.id(), base, "Locked", "member change");
        long other = pendingRevision(new Page(pageId, "locked", base), createActiveUser().id(), base, "Locked", "x");

        mockMvc.perform(approve(pending, editorCookie, 0)).andExpect(status().isForbidden());
        mockMvc.perform(reject(pending, editorCookie, 0)).andExpect(status().isForbidden());
        assertThat(revisionStatus(pending)).isEqualTo("PENDING");
        assertThat(getBody("/wiki/queue/" + pending, editorCookie)).doesNotContain("/approve");

        Cookie moderator = moderatorCookie(createActiveUser());
        assertThat(getBody("/wiki/queue/" + pending, moderator)).contains("/approve");
        mockMvc.perform(approve(pending, moderator, 0)).andExpect(redirectedUrl("/wiki/queue?notice=approved"));
        mockMvc.perform(reject(other, moderator, 0)).andExpect(redirectedUrl("/wiki/queue?notice=rejected"));
        assertThat(currentRevisionOf(pageId)).isEqualTo(pending);
        assertThat(revisionStatus(other)).isEqualTo("REJECTED");
    }

    // ---- 6. roles on the controller methods

    @Test
    void revertLockUnlockDelete_rolsuzVeYetersizRolde403_durumDegismez() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "v1", editor.id());
        long second = approvedRevision(page, editor.id(), "Hero", "v2");
        String base = wiki.pageUrl("hero");

        for (Cookie cookie : List.of(authorCookie, cookieWithRoles(author, "DEVELOPER"))) {
            mockMvc.perform(postAs(base + "/revert/" + page.revisionId(), cookie)).andExpect(status().isForbidden());
            mockMvc.perform(postAs(base + "/lock", cookie)).andExpect(status().isForbidden());
            mockMvc.perform(postAs(base + "/unlock", cookie)).andExpect(status().isForbidden());
            mockMvc.perform(postAs(base + "/delete", cookie)).andExpect(status().isForbidden());
        }
        mockMvc.perform(postAs(base + "/lock", editorCookie)).andExpect(status().isForbidden());
        mockMvc.perform(postAs(base + "/unlock", editorCookie)).andExpect(status().isForbidden());
        mockMvc.perform(postAs(base + "/delete", editorCookie)).andExpect(status().isForbidden());

        assertThat(pageStatus(page.id())).isEqualTo("PUBLISHED");
        assertThat(currentRevisionOf(page.id())).isEqualTo(second);
        assertThat(count("select count(*) from wiki_pages where id = ? and locked = false", page.id())).isEqualTo(1);
        mockMvc.perform(postAs(base + "/revert/" + page.revisionId(), editorCookie))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(postAs(base + "/lock", moderatorCookie(createActiveUser())))
                .andExpect(status().is3xxRedirection());
    }

    // ---- 7. reputation only from a review, limit of in-place updates

    @Test
    void dogrudanYayin_itibarVermez_onayVerir() throws Exception {
        long before = reputationOf(editor);
        mockMvc.perform(wikiForm(wiki.url() + "/new", editorCookie, "Direct", "text"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(wikiForm(wiki.pageUrl("direct") + "/edit", editorCookie, "Direct", "text two"))
                .andExpect(status().is3xxRedirection());
        assertThat(reputationOf(editor)).isEqualTo(before);

        Page page = publishedPage(wiki, "reviewed", "Reviewed", "x", editor.id());
        long pending = pendingRevision(page, author.id(), page.revisionId(), "Reviewed", "y");
        long authorBefore = reputationOf(author);
        mockMvc.perform(approve(pending, editorCookie, 0)).andExpect(redirectedUrl("/wiki/queue?notice=approved"));
        assertThat(reputationOf(author)).isEqualTo(authorBefore + 2);
        assertThat(reputationOf(editor)).isEqualTo(before);
    }

    @Test
    void yerindeGuncelleme_24SaattePlus60Sinir_eskiKayitlarSayilmaz() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "original", editor.id());
        pendingRevision(page, author.id(), page.revisionId(), "Hero", "proposal");
        String url = wiki.pageUrl("hero") + "/edit";
        for (int i = 0; i < WikiEditService.MAX_REPLACEMENTS_PER_DAY - 1; i++) {
            jdbc.update("insert into wiki_revision_replacements (author_id) values (?)", author.id());
        }
        for (int i = 0; i < 20; i++) {
            jdbc.update("insert into wiki_revision_replacements (author_id, created_at) values (?, now() - interval '30 hours')",
                    author.id());
        }

        mockMvc.perform(wikiForm(url, authorCookie, "Hero", "update 1")).andExpect(status().is3xxRedirection());
        String body = mockMvc.perform(wikiForm(url, authorCookie, "Hero", "update 2")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("too many edits waiting for review");
        assertThat(jdbc.queryForObject("select content_md from wiki_revisions where page_id = ? and author_id = ?",
                String.class, page.id(), author.id())).isEqualTo("update 1");
    }

    // ---- 9. visibility of other people's pending pages

    @Test
    void baskasininBekleyenSayfasi_yeniFormdaYonlendirmeYok_yazarVeEditorYonlenir() throws Exception {
        pendingPage(wiki, "secret-page", "Secret Page", "text", author.id());
        String newUrl = wiki.url() + "/new?title=Secret Page";
        String editUrl = wiki.pageUrl("secret-page") + "/edit";

        mockMvc.perform(get(newUrl).cookie(userCookie(createActiveUser()))).andExpect(status().isOk());
        mockMvc.perform(get(newUrl).cookie(authorCookie)).andExpect(redirectedUrl(editUrl));
        mockMvc.perform(get(newUrl).cookie(editorCookie)).andExpect(redirectedUrl(editUrl));
        mockMvc.perform(wikiForm(wiki.url() + "/new", userCookie(createActiveUser()), "Secret Page", "x"))
                .andExpect(status().isOk());
    }

    @Test
    void baskasininBekleyenSayfasinaPostEdit_404_yazarVeEditorIcinVarlikKorunur() throws Exception {
        Page page = pendingPage(wiki, "fresh", "Fresh", "v1", author.id());
        String url = wiki.pageUrl("fresh") + "/edit";

        mockMvc.perform(wikiForm(url, userCookie(createActiveUser()), "Fresh", "hack")).andExpect(status().isNotFound());
        mockMvc.perform(wikiForm(url, authorCookie, "Fresh", "v2")).andExpect(status().is3xxRedirection());
        mockMvc.perform(wikiForm(url, editorCookie, "Fresh", "reviewer edit")).andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("select content_md from wiki_revisions where id = ?", String.class,
                page.revisionId())).isEqualTo("v2");
    }

    // ---- 8. NUL characters and control characters

    @Test
    void aramaMetniNulIcerirse_servisKatmaninda500Vermez() {
        assertThat(wikiQueryService.index(wiki.slug(), "a\u0000b", null)).isNotNull();
        assertThat(wikiQueryService.index(wiki.slug(), "\u0000\u0001\u001f", null).query()).isEmpty();
        assertThat(adminUserService.search("a\u0000b", null, author.id())).isNotNull();
        assertThat(adminGameService.list("a\u0000b", 0)).isNotNull();
    }

    @Test
    void nulKarakteriIcerenIstek_400Json_kayitOlusmaz() throws Exception {
        mockMvc.perform(wikiForm(wiki.url() + "/new", editorCookie, "Nul\u0000Title", "text"))
                .andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"status\":400")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"timestamp\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"message\"")));
        mockMvc.perform(wikiForm(wiki.url() + "/new", editorCookie, "Nul Content", "te\u0000xt"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(wiki.url() + "/preview").with(csrf()).cookie(editorCookie).param("contentMd", "a\u0000"))
                .andExpect(status().isBadRequest());

        assertThat(pageCount(wiki)).isZero();
    }

    @Test
    void buildVeKatalogFormlarinaNul_400_veri_olusmaz() throws Exception {
        long builds = count("select count(*) from builds");
        long games = count("select count(*) from games");

        mockMvc.perform(post(wiki.url().replace("/wiki", "/builds") + "/new").with(csrf()).cookie(authorCookie)
                .param("title", "Bad\u0000Build")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/admin/games").with(csrf()).cookie(adminCookie(createAdmin()))
                .param("name", "Bad\u0000Game").param("developerName", "Studio")).andExpect(status().isBadRequest());

        assertThat(count("select count(*) from builds")).isEqualTo(builds);
        assertThat(count("select count(*) from games")).isEqualTo(games);
    }

    @Test
    void multipartDosyaIcerigindekiNulBytelari_filtreyeTakilmaz() throws Exception {
        long id = createGame("nul-cover-" + unique(), "Nul cover", "DRAFT");
        byte[] bytes = {0, 0, 0, 1, 2, 3, 0, 0};

        MvcResult result = mockMvc.perform(multipart("/admin/games/" + id + "/cover")
                .file(new MockMultipartFile("file", "x.png", "image/png", bytes)).with(csrf())
                .cookie(adminCookie(createAdmin()))).andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("invalid character");
        assertThat(result.getResponse().getStatus()).isLessThan(500);
    }
}
