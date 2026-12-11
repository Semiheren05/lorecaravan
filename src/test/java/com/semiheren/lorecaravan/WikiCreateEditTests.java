package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Creating and editing wiki pages. */
class WikiCreateEditTests extends WikiIntegrationTestBase {

    private Wiki wiki;
    private TestUser member;
    private TestUser editor;
    private Cookie memberCookie;
    private Cookie editorCookie;

    @BeforeEach
    void setUp() {
        wiki = createWiki();
        member = createActiveUser();
        editor = createActiveUser();
        memberCookie = userCookie(member);
        editorCookie = editorCookie(editor);
    }

    private String newUrl() {
        return wiki.url() + "/new";
    }


    // ---- create

    @Test
    void anonimOlusturma_loginSayfasinaYonlenir() throws Exception {
        mockMvc.perform(get(newUrl())).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("/login*"));
        mockMvc.perform(wikiForm(newUrl(), null, "Title", "text")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(pageCount(wiki)).isZero();
    }

    @Test
    void csrfTokenSiz_olusturma_403() throws Exception {
        mockMvc.perform(post(newUrl()).cookie(memberCookie).param("title", "T").param("contentMd", "x")
                .param("licenseAccepted", "true")).andExpect(status().isForbidden());

        assertThat(pageCount(wiki)).isZero();
    }

    @Test
    void uyeFormuAcar_200() throws Exception {
        assertThat(mockMvc.perform(get(newUrl()).param("title", "My Title").cookie(memberCookie)).andReturn().getResponse().getContentAsString()).contains("value=\"My Title\"")
                .contains("licenseAccepted");
    }

    @Test
    void telifOnayKutusuOlmadan_formHatasi_sayfaOlusmaz() throws Exception {
        String body = mockMvc.perform(post(newUrl()).with(csrf()).cookie(memberCookie).param("title", "Hero")
                .param("contentMd", "text")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        assertThat(body).contains("Confirm that the text is yours");
        assertThat(pageCount(wiki)).isZero();
    }

    @Test
    void bosBaslikVeIcerik_gerekliHatasi() throws Exception {
        String body = mockMvc.perform(wikiForm(newUrl(), memberCookie, "  ", "")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("This field is required.");
        assertThat(pageCount(wiki)).isZero();
    }

    @Test
    void cokUzunBaslik_boyutHatasi_160Gecer() throws Exception {
        mockMvc.perform(wikiForm(newUrl(), memberCookie, "a".repeat(161), "x")).andExpect(status().isOk());
        assertThat(pageCount(wiki)).isZero();

        mockMvc.perform(wikiForm(newUrl(), memberCookie, "a".repeat(160), "x")).andExpect(status().is3xxRedirection());
        assertThat(pageCount(wiki)).isEqualTo(1);
    }

    @Test
    void uyeSayfaOlusturur_sayfaVeRevizyonPendingOlur_kuyrukta() throws Exception {
        mockMvc.perform(wikiForm(newUrl(), memberCookie, "Brand New", "hello"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/brand-new?notice=submitted"));

        long page = count("select id from wiki_pages where game_id = ? and slug = 'brand-new'", wiki.gameId());
        assertThat(pageStatus(page)).isEqualTo("PENDING");
        assertThat(currentRevisionOf(page)).isNull();
        assertThat(count("select count(*) from wiki_revisions where page_id = ? and status = 'PENDING' "
                + "and author_id = ? and base_revision_id is null", page, member.id())).isEqualTo(1);
        assertThat(getBody("/wiki/queue", editorCookie)).contains("Brand New").contains("New page");
        assertThat(reputationOf(member)).isZero();
    }

    @Test
    void editorSayfaOlusturur_dogrudanYayinlanirItibarDegismez() throws Exception {
        long before = reputationOf(editor);

        mockMvc.perform(wikiForm(newUrl(), editorCookie, "Editor Page", "see [[Category:Lore]]"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/editor-page?notice=published"));

        long page = count("select id from wiki_pages where game_id = ? and slug = 'editor-page'", wiki.gameId());
        assertThat(pageStatus(page)).isEqualTo("PUBLISHED");
        Long current = currentRevisionOf(page);
        assertThat(current).isNotNull();
        assertThat(revisionStatus(current)).isEqualTo("APPROVED");
        assertThat(categorySlugs(page)).containsExactly("lore");
        assertThat(reputationOf(editor)).isEqualTo(before);
        mockMvc.perform(get(wiki.pageUrl("editor-page"))).andExpect(status().isOk());
    }

    @Test
    void moderatorVeAdminDeDogrudanYayinlar() throws Exception {
        TestUser mod = createActiveUser();
        TestUser admin = createActiveUser();

        mockMvc.perform(wikiForm(newUrl(), moderatorCookie(mod), "Mod Page", "x"))
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/mod-page?notice=published"));
        mockMvc.perform(wikiForm(newUrl(), adminRoleCookie(admin), "Admin Page", "x"))
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/admin-page?notice=published"));
    }

    @Test
    void ayniBaslikliVarOlanSayfa_formAcilirkenDuzenlemeyeYonlenir() throws Exception {
        publishedPage(wiki, "existing-page", "Existing Page", "x", editor.id());

        mockMvc.perform(get(newUrl()).param("title", "Existing Page").cookie(memberCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/existing-page/edit"));
    }

    @Test
    void ayniBaslikliVarOlanSayfa_postHataVerir() throws Exception {
        publishedPage(wiki, "existing-page", "Existing Page", "x", editor.id());

        String body = mockMvc.perform(wikiForm(newUrl(), memberCookie, "existing   PAGE", "text"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("A page with this title already exists");
        assertThat(pageCount(wiki)).isEqualTo(1);
    }

    @Test
    void bekleyenSayfaBasligiTekrarKullanilamaz() throws Exception {
        pendingPage(wiki, "waiting", "Waiting", "x", editor.id());

        String body = mockMvc.perform(wikiForm(newUrl(), memberCookie, "Waiting", "text")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("waiting for review");
        assertThat(pageCount(wiki)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"new", "Preview", "CATEGORY", "  new  "})
    void rezerveSlugBasliklari_reddedilir(String title) throws Exception {
        String body = mockMvc.perform(wikiForm(newUrl(), editorCookie, title, "text")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("not reserved");
        assertThat(pageCount(wiki)).isZero();
    }

    @Test
    void sembolluBaslik_slugBosOldugundanReddedilir() throws Exception {
        String body = mockMvc.perform(wikiForm(newUrl(), memberCookie, "???", "text")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("not reserved");
    }

    @Test
    void silinmisSayfaBasligiYenidenKullanilabilir() throws Exception {
        long id = insertPage(wiki, "old-one", "Old One", "DELETED", true);
        insertRevision(id, editor.id(), null, "Old One", "old", "REJECTED");

        mockMvc.perform(wikiForm(newUrl(), memberCookie, "Old One", "fresh start"))
                .andExpect(status().is3xxRedirection());

        // the deleted page keeps its row and history; the new page is a new row
        assertThat(pageStatus(id)).isEqualTo("DELETED");
        assertThat(pageCount(wiki)).isEqualTo(2);
        long fresh = count("select id from wiki_pages where game_id = ? and slug = 'old-one' and status <> 'DELETED'",
                wiki.gameId());
        assertThat(fresh).isNotEqualTo(id);
        assertThat(pageStatus(fresh)).isEqualTo("PENDING");
        assertThat(revisionCount(id)).isEqualTo(1);
        assertThat(revisionCount(fresh)).isEqualTo(1);
    }

    @Test
    void spamSiniri_30BekleyenRevizyonVarsa31incisiReddedilir() throws Exception {
        long pageId = insertPage(wiki, "bulk", "Bulk", "PENDING", false);
        for (int i = 0; i < 29; i++) {
            insertRevision(pageId, member.id(), null, "Bulk", "text " + i, "PENDING");
        }

        mockMvc.perform(wikiForm(newUrl(), memberCookie, "Thirtieth", "x")).andExpect(status().is3xxRedirection());
        String body = mockMvc.perform(wikiForm(newUrl(), memberCookie, "Thirty First", "x"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("too many edits waiting for review");
        assertThat(count("select count(*) from wiki_pages where game_id = ? and slug = 'thirty-first'",
                wiki.gameId())).isZero();
    }

    @Test
    void spamSiniri_editorIcinGecerliDegil() throws Exception {
        long pageId = insertPage(wiki, "bulk", "Bulk", "PENDING", false);
        for (int i = 0; i < 35; i++) {
            insertRevision(pageId, editor.id(), null, "Bulk", "text " + i, "PENDING");
        }

        mockMvc.perform(wikiForm(newUrl(), editorCookie, "Editor Free", "x")).andExpect(status().is3xxRedirection());
    }

    @Test
    void spamSiniri_onayliVeEskiRevizyonlarSayilmaz() throws Exception {
        long pageId = insertPage(wiki, "bulk", "Bulk", "PUBLISHED", false);
        for (int i = 0; i < 40; i++) {
            insertRevision(pageId, member.id(), null, "Bulk", "approved " + i, "APPROVED");
        }

        mockMvc.perform(wikiForm(newUrl(), memberCookie, "Still Ok", "x")).andExpect(status().is3xxRedirection());
    }

    @Test
    void onizleme_anonimLogin_uyeRenderEder_xssTemizlenir() throws Exception {
        mockMvc.perform(post(wiki.url() + "/preview").with(csrf()).param("contentMd", "x"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));

        String body = mockMvc.perform(post(wiki.url() + "/preview").with(csrf()).cookie(memberCookie)
                .param("contentMd", "**bold** <script>alert(1)</script> [x](javascript:alert(1)) [[Nope Page]]"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("<strong>bold</strong>").contains("wiki-missing")
                .doesNotContain("<script>alert(1)").doesNotContain("href=\"javascript");
    }

    // ---- edit

    private Page hero() {
        return publishedPage(wiki, "hero", "Hero", "original text", editor.id());
    }

    @Test
    void uyeDuzenlemesi_pendingOlur_sayfaIcerigiDegismez() throws Exception {
        Page page = hero();

        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", memberCookie, "Hero", "member change"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/hero?notice=submitted"));

        assertThat(currentRevisionOf(page.id())).isEqualTo(page.revisionId());
        assertThat(pendingCount(page.id(), member)).isEqualTo(1);
        assertThat(count("select count(*) from wiki_revisions where page_id = ? and base_revision_id = ?",
                page.id(), page.revisionId())).isEqualTo(1);
        assertThat(getBody(wiki.pageUrl("hero"), null)).contains("original text").doesNotContain("member change");
    }

    @Test
    void ayniUyeninIkinciDuzenlemesi_yeniRevizyonOlusturmaz_bekleyeniGunceller() throws Exception {
        Page page = hero();
        String url = wiki.pageUrl("hero") + "/edit";

        mockMvc.perform(wikiForm(url, memberCookie, "Hero", "first try")).andExpect(status().is3xxRedirection());
        mockMvc.perform(wikiForm(url, memberCookie, "Hero", "second try")).andExpect(status().is3xxRedirection());

        assertThat(revisionCount(page.id())).isEqualTo(2);
        assertThat(pendingCount(page.id(), member)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select content_md from wiki_revisions where page_id = ? and status = 'PENDING'",
                String.class, page.id())).isEqualTo("second try");
    }

    @Test
    void uyeBekleyenDuzenlemeyiFormdaGorur() throws Exception {
        Page page = hero();
        pendingRevision(page, member.id(), page.revisionId(), "Hero", "my pending words");

        String body = getBody(wiki.pageUrl("hero") + "/edit", memberCookie);

        assertThat(body).contains("my pending words").contains("changing your pending edit");
    }

    @Test
    void farkliUyelerinDuzenlemeleri_ayriRevizyonlar() throws Exception {
        Page page = hero();
        TestUser second = createActiveUser();

        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", memberCookie, "Hero", "one"));
        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", userCookie(second), "Hero", "two"));

        assertThat(count("select count(*) from wiki_revisions where page_id = ? and status = 'PENDING'", page.id()))
                .isEqualTo(2);
    }

    @Test
    void icerikDegismemisse_hataVerir_revizyonOlusmaz() throws Exception {
        Page page = hero();

        String body = mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", memberCookie, "Hero", "original text"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("Nothing changed");
        assertThat(revisionCount(page.id())).isEqualTo(1);
    }

    @Test
    void satirSonuBosluguFarki_degisiklikSayilmaz() throws Exception {
        Page page = hero();

        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", editorCookie, "Hero", "original text  \r\n\r\n"))
                .andExpect(status().isOk());

        assertThat(revisionCount(page.id())).isEqualTo(1);
    }

    @Test
    void editorDuzenlemesi_dogrudanYayinlanirItibarDegismez() throws Exception {
        Page page = hero();
        long before = reputationOf(editor);

        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", editorCookie, "Hero", "better text [[Category:Heroes]]"))
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/hero?notice=published"));

        assertThat(currentRevisionOf(page.id())).isNotEqualTo(page.revisionId());
        assertThat(reputationOf(editor)).isEqualTo(before);
        assertThat(categorySlugs(page.id())).containsExactly("heroes");
        assertThat(getBody(wiki.pageUrl("hero"), null)).contains("better text");
    }

    @Test
    void baslikDegisir_adresDegismez() throws Exception {
        Page page = hero();

        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", editorCookie, "Hero Renamed", "original text"))
                .andExpect(status().is3xxRedirection());

        assertThat(jdbc.queryForObject("select slug from wiki_pages where id = ?", String.class, page.id()))
                .isEqualTo("hero");
        assertThat(jdbc.queryForObject("select title from wiki_pages where id = ?", String.class, page.id()))
                .isEqualTo("Hero Renamed");
    }

    @Test
    void kilitliSayfa_uyeVeEditor403_moderatorVeAdminDuzenler() throws Exception {
        Page page = hero();
        jdbc.update("update wiki_pages set locked = true where id = ?", page.id());
        String url = wiki.pageUrl("hero") + "/edit";

        mockMvc.perform(wikiForm(url, memberCookie, "Hero", "a")).andExpect(status().isForbidden());
        mockMvc.perform(wikiForm(url, editorCookie, "Hero", "b")).andExpect(status().isForbidden());
        mockMvc.perform(get(url).cookie(memberCookie)).andExpect(status().isForbidden());
        mockMvc.perform(get(url).cookie(editorCookie)).andExpect(status().isForbidden());
        assertThat(revisionCount(page.id())).isEqualTo(1);

        mockMvc.perform(wikiForm(url, moderatorCookie(createActiveUser()), "Hero", "c"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(wikiForm(url, adminRoleCookie(createActiveUser()), "Hero", "d"))
                .andExpect(status().is3xxRedirection());
        assertThat(revisionCount(page.id())).isEqualTo(3);
    }

    @Test
    void reviewerEskiBaseRevisionIdIle_cakismaHatasi() throws Exception {
        Page page = hero();
        long second = approvedRevision(page, editor.id(), "Hero", "newer text");

        String body = mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", editorCookie, "Hero", "late change")
                .param("baseRevisionId", String.valueOf(page.revisionId()))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("Somebody else changed this page");
        assertThat(currentRevisionOf(page.id())).isEqualTo(second);
        assertThat(revisionCount(page.id())).isEqualTo(2);
    }

    @Test
    void reviewerGuncelBaseRevisionIdIle_kaydeder() throws Exception {
        Page page = hero();

        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", editorCookie, "Hero", "fresh change")
                .param("baseRevisionId", String.valueOf(page.revisionId()))).andExpect(status().is3xxRedirection());

        assertThat(revisionCount(page.id())).isEqualTo(2);
    }

    @Test
    void baseRevisionIdTipHatasi_500Vermez_formHatasiyla200() throws Exception {
        Page page = hero();

        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", editorCookie, "Hero", "changed")
                .param("baseRevisionId", "abc")).andExpect(status().isOk());
        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", memberCookie, "Hero", "changed")
                .param("baseRevisionId", "999999999999999999999999")).andExpect(status().isOk());
        mockMvc.perform(wikiForm(newUrl(), memberCookie, "Typed", "x").param("baseRevisionId", "abc"))
                .andExpect(status().isOk());

        assertThat(revisionCount(page.id())).isEqualTo(1);
    }

    @Test
    void uyeBaskaSayfaninRevizyonunuBaseVerirse_guncelBaseKullanilir() throws Exception {
        Page page = hero();
        Page foreign = publishedPage(wiki, "foreign", "Foreign", "text", editor.id());

        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", memberCookie, "Hero", "changed")
                .param("baseRevisionId", String.valueOf(foreign.revisionId()))).andExpect(status().is3xxRedirection());

        assertThat(count("select count(*) from wiki_revisions where page_id = ? and base_revision_id = ?",
                page.id(), page.revisionId())).isEqualTo(1);
    }

    @Test
    void bekleyenYeniSayfa_yazariYerindeDuzenler_baskasiDuzenleyemez() throws Exception {
        Page page = pendingPage(wiki, "fresh", "Fresh", "v1", member.id());
        String url = wiki.pageUrl("fresh") + "/edit";

        mockMvc.perform(wikiForm(url, memberCookie, "Fresh", "v2")).andExpect(status().is3xxRedirection());
        mockMvc.perform(wikiForm(url, userCookie(createActiveUser()), "Fresh", "hack"))
                .andExpect(status().isNotFound());
        mockMvc.perform(wikiForm(url, editorCookie, "Fresh", "reviewer edit")).andExpect(status().isForbidden());

        assertThat(revisionCount(page.id())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select content_md from wiki_revisions where id = ?", String.class,
                page.revisionId())).isEqualTo("v2");
    }

    @Test
    void duzenleme_anonimLogin_csrfSiz403_olmayanSayfa404() throws Exception {
        hero();

        mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", null, "Hero", "x"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        mockMvc.perform(post(wiki.pageUrl("hero") + "/edit").cookie(memberCookie).param("title", "Hero")
                .param("contentMd", "x").param("licenseAccepted", "true")).andExpect(status().isForbidden());
        mockMvc.perform(wikiForm(wiki.pageUrl("nothing") + "/edit", memberCookie, "T", "x"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(wiki.pageUrl("nothing") + "/edit").cookie(memberCookie)).andExpect(status().isNotFound());
    }

    @Test
    void duzenlemede_telifKutusuZorunlu() throws Exception {
        Page page = hero();

        String body = mockMvc.perform(post(wiki.pageUrl("hero") + "/edit").with(csrf()).cookie(memberCookie)
                .param("title", "Hero").param("contentMd", "other")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();

        assertThat(body).contains("Confirm that the text is yours");
        assertThat(revisionCount(page.id())).isEqualTo(1);
    }

    @Test
    void duzenlemeFormu_mevcutIcerikleAcilir() throws Exception {
        Page page = hero();

        String body = getBody(wiki.pageUrl("hero") + "/edit", memberCookie);

        assertThat(body).contains("original text").contains("name=\"baseRevisionId\"")
                .contains("value=\"" + page.revisionId() + "\"");
    }

    @Test
    void spamSiniri_duzenlemeyiDeKapsar() throws Exception {
        Page page = hero();
        long bulk = insertPage(wiki, "bulk", "Bulk", "PENDING", false);
        for (int i = 0; i < 30; i++) {
            insertRevision(bulk, member.id(), null, "Bulk", "x" + i, "PENDING");
        }

        String body = mockMvc.perform(wikiForm(wiki.pageUrl("hero") + "/edit", memberCookie, "Hero", "blocked"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("too many edits");
        assertThat(pendingCount(page.id(), member)).isZero();
    }
}
