package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** History, single revisions, diffs, revert, lock and delete. */
class WikiHistoryTests extends WikiIntegrationTestBase {

    private Wiki wiki;
    private TestUser original;
    private TestUser member;
    private TestUser stranger;
    private TestUser editor;
    private Page page;
    private long r2;
    private long pendingByMember;
    private long rejectedByStranger;

    @BeforeEach
    void setUp() {
        wiki = createWiki();
        original = createActiveUser();
        member = createActiveUser();
        stranger = createActiveUser();
        editor = createActiveUser();
        page = publishedPage(wiki, "hero", "Hero", "first line\nsecond line", original.id());
        r2 = approvedRevision(page, original.id(), "Hero", "first line\nsecond line changed");
        pendingByMember = pendingRevision(page, member.id(), r2, "Hero", "pending words");
        rejectedByStranger = insertRevision(page.id(), stranger.id(), r2, "Hero", "rejected words", "REJECTED");
    }

    private String hero(String suffix) {
        return wiki.pageUrl("hero") + suffix;
    }

    private String diffUrl(long from, long to) {
        return hero("/diff?from=" + from + "&to=" + to);
    }

    // ---- history

    @Test
    void gecmis_anonimeYalnizOnayliRevizyonlariGosterir() throws Exception {
        String body = getBody(hero("/history"), null);

        assertThat(body).contains("/revisions/" + page.revisionId()).contains("/revisions/" + r2);
        assertThat(body).doesNotContain("/revisions/" + pendingByMember).doesNotContain("/revisions/" + rejectedByStranger);
    }

    @Test
    void gecmis_yazarKendiBekleyeniniGorur_baskasininkini_gormez() throws Exception {
        String body = getBody(hero("/history"), userCookie(member));

        assertThat(body).contains("/revisions/" + pendingByMember).doesNotContain("/revisions/" + rejectedByStranger);
    }

    @Test
    void gecmis_reviewerHepsiniGorur() throws Exception {
        String body = getBody(hero("/history"), editorCookie(editor));

        assertThat(body).contains("/revisions/" + pendingByMember).contains("/revisions/" + rejectedByStranger)
                .contains("/revisions/" + page.revisionId());
    }

    @Test
    void gecmis_gecerliRevizyonRozetiVeSayfalamaParametresiSacmaysa500Degil() throws Exception {
        assertThat(getBody(hero("/history"), null)).contains("Current");
        mockMvc.perform(get(hero("/history?page=abc"))).andExpect(status().isOk());
        mockMvc.perform(get(hero("/history?page=9999"))).andExpect(status().isOk());
    }

    @Test
    void gecmis_reviewerGeriAlmaDugmesiGorur_uyeGormez() throws Exception {
        assertThat(getBody(hero("/history"), editorCookie(editor))).contains("/revert/" + page.revisionId());
        assertThat(getBody(hero("/history"), userCookie(member))).doesNotContain("/revert/");
        assertThat(getBody(hero("/history"), null)).doesNotContain("/revert/");
    }

    // ---- revision

    @Test
    void revizyon_onaylilar_herkeseAcik() throws Exception {
        mockMvc.perform(get(hero("/revisions/" + page.revisionId()))).andExpect(status().isOk());
        assertThat(getBody(hero("/revisions/" + r2), null)).contains("second line changed");
    }

    @Test
    void revizyon_bekleyenYalnizYazarVeReviewere() throws Exception {
        String url = hero("/revisions/" + pendingByMember);

        mockMvc.perform(get(url)).andExpect(status().isNotFound());
        mockMvc.perform(get(url).cookie(userCookie(stranger))).andExpect(status().isNotFound());
        mockMvc.perform(get(url).cookie(userCookie(member))).andExpect(status().isOk());
        mockMvc.perform(get(url).cookie(editorCookie(editor))).andExpect(status().isOk());
    }

    @Test
    void revizyon_reddedilenYalnizYazarVeReviewere() throws Exception {
        String url = hero("/revisions/" + rejectedByStranger);

        mockMvc.perform(get(url)).andExpect(status().isNotFound());
        mockMvc.perform(get(url).cookie(userCookie(member))).andExpect(status().isNotFound());
        mockMvc.perform(get(url).cookie(userCookie(stranger))).andExpect(status().isOk());
        mockMvc.perform(get(url).cookie(moderatorCookie(editor))).andExpect(status().isOk());
    }

    @Test
    void revizyon_baskaSayfaninRevizyonu_404_idor() throws Exception {
        Page other = publishedPage(wiki, "other", "Other", "other text", original.id());

        mockMvc.perform(get(hero("/revisions/" + other.revisionId()))).andExpect(status().isNotFound());
        mockMvc.perform(get(hero("/revisions/" + other.revisionId())).cookie(adminRoleCookie(editor)))
                .andExpect(status().isNotFound());
    }

    @Test
    void revizyon_sayiOlmayanVeOlmayanId_404() throws Exception {
        mockMvc.perform(get(hero("/revisions/abc"))).andExpect(status().isNotFound());
        mockMvc.perform(get(hero("/revisions/987654321"))).andExpect(status().isNotFound());
    }

    // ---- diff

    @Test
    void diff_onayliIkiRevizyon_anonimeAcik_degisiklikGorunur() throws Exception {
        String body = getBody(diffUrl(page.revisionId(), r2), null);

        assertThat(body).contains("second line changed").contains("diff-change");
    }

    @Test
    void diff_ayniRevizyon_ozdesMesaji() throws Exception {
        assertThat(getBody(diffUrl(r2, r2), null)).contains("The texts are identical.");
    }

    @Test
    void diff_gorunmeyenRevizyonla_404_gorebilenlerIcin200() throws Exception {
        mockMvc.perform(get(diffUrl(r2, pendingByMember))).andExpect(status().isNotFound());
        mockMvc.perform(get(diffUrl(pendingByMember, r2))).andExpect(status().isNotFound());
        mockMvc.perform(get(diffUrl(r2, pendingByMember)).cookie(userCookie(stranger)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(diffUrl(r2, pendingByMember)).cookie(userCookie(member))).andExpect(status().isOk());
        mockMvc.perform(get(diffUrl(r2, rejectedByStranger)).cookie(editorCookie(editor)))
                .andExpect(status().isOk());
    }

    @Test
    void diff_baskaSayfaninRevizyonuyla_404_idor() throws Exception {
        Page other = publishedPage(wiki, "other", "Other", "other secret", original.id());

        mockMvc.perform(get(diffUrl(r2, other.revisionId()))).andExpect(status().isNotFound());
        mockMvc.perform(get(diffUrl(other.revisionId(), r2))).andExpect(status().isNotFound());
        mockMvc.perform(get(diffUrl(other.revisionId(), r2)).cookie(adminRoleCookie(editor)))
                .andExpect(status().isNotFound());
        assertThat(getBody(diffUrl(r2, other.revisionId()), adminRoleCookie(editor))).doesNotContain("other secret");
    }

    @Test
    void diff_idSayiDegilse_400() throws Exception {
        mockMvc.perform(get(hero("/diff?from=abc&to=" + r2))).andExpect(status().isBadRequest());
        mockMvc.perform(get(hero("/diff?from=" + r2 + "&to=abc"))).andExpect(status().isBadRequest());
        mockMvc.perform(get(hero("/diff?from=1.5&to=" + r2))).andExpect(status().isBadRequest());
        mockMvc.perform(get(hero("/diff?from=" + r2))).andExpect(status().isBadRequest());
        mockMvc.perform(get(hero("/diff"))).andExpect(status().isBadRequest());
    }

    @Test
    void diff_olmayanRevizyon_404() throws Exception {
        mockMvc.perform(get(diffUrl(r2, 987654321L))).andExpect(status().isNotFound());
    }

    @Test
    void diff_scriptIcerigi_kacirilir() throws Exception {
        long evil = approvedRevision(page, original.id(), "Hero",
                "first line\n<script>alert(1)</script><img src=x onerror=alert(2)>");

        String body = getBody(diffUrl(r2, evil), null);

        assertThat(body).doesNotContain("<script>alert(1)").doesNotContain("<img src=x");
        assertThat(body).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
    }

    @Test
    void revizyonVeSayfa_scriptIcerigiCalistirilamaz() throws Exception {
        long evil = approvedRevision(page, original.id(), "Hero",
                "<script>alert(1)</script> [x](javascript:alert(1)) <img src=x onerror=alert(2)>");

        assertThat(getBody(hero(""), null)).doesNotContain("<script>alert(1)").doesNotContain("href=\"javascript")
                .doesNotContain("<img src=x");
        assertThat(getBody(hero("/revisions/" + evil), null)).doesNotContain("<script>alert(1)")
                .doesNotContain("href=\"javascript");
    }

    @Test
    void diff_cokBuyukMetin_tooLargeMesajiVerir() throws Exception {
        String huge = "line\n".repeat(4_500);
        long big = approvedRevision(page, original.id(), "Hero", huge);

        String body = getBody(diffUrl(r2, big), null);

        assertThat(body).contains("too long to compare");
    }

    // ---- revert

    @Test
    void revert_userVeAnonim_reddedilir() throws Exception {
        mockMvc.perform(postAs(hero("/revert/" + page.revisionId()), userCookie(member)))
                .andExpect(status().isForbidden());
        mockMvc.perform(postAs(hero("/revert/" + page.revisionId()), null)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(post(hero("/revert/" + page.revisionId())).cookie(editorCookie(editor)))
                .andExpect(status().isForbidden());

        assertThat(currentRevisionOf(page.id())).isEqualTo(r2);
    }

    @Test
    void revert_editorEskiIcerigiYeniOnayliRevizyonOlarakKaydeder_itibarDegismez() throws Exception {
        long editorBefore = reputationOf(editor);
        long originalBefore = reputationOf(original);
        long revisions = revisionCount(page.id());

        mockMvc.perform(postAs(hero("/revert/" + page.revisionId()), editorCookie(editor)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/hero?notice=reverted"));

        Long current = currentRevisionOf(page.id());
        assertThat(current).isNotIn(page.revisionId(), r2);
        assertThat(revisionCount(page.id())).isEqualTo(revisions + 1);
        assertThat(revisionStatus(current)).isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("select content_md from wiki_revisions where id = ?", String.class, current))
                .isEqualTo("first line\nsecond line");
        assertThat(jdbc.queryForObject("select author_id from wiki_revisions where id = ?", Long.class, current))
                .isEqualTo(editor.id());
        assertThat(reputationOf(editor)).isEqualTo(editorBefore);
        assertThat(reputationOf(original)).isEqualTo(originalBefore);
        assertThat(getBody(hero(""), null)).contains("second line").doesNotContain("second line changed");
    }

    @Test
    void revert_zatenGecerliRevizyon_degisiklikYok_nochangeBildirimi() throws Exception {
        long revisions = revisionCount(page.id());

        mockMvc.perform(postAs(hero("/revert/" + r2), editorCookie(editor)))
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/hero/history?notice=nochange"));

        assertThat(revisionCount(page.id())).isEqualTo(revisions);
    }

    @Test
    void revert_baskaSayfaninRevizyonu_404() throws Exception {
        Page other = publishedPage(wiki, "other", "Other", "other text", original.id());

        mockMvc.perform(postAs(hero("/revert/" + other.revisionId()), editorCookie(editor)))
                .andExpect(status().isNotFound());

        assertThat(currentRevisionOf(page.id())).isEqualTo(r2);
    }

    @Test
    void revert_sayiOlmayanVeOlmayanId_404() throws Exception {
        mockMvc.perform(postAs(hero("/revert/abc"), editorCookie(editor))).andExpect(status().isNotFound());
        mockMvc.perform(postAs(hero("/revert/987654321"), editorCookie(editor))).andExpect(status().isNotFound());
    }

    @Test
    void revert_bekleyenVeReddedilenRevizyon_400() throws Exception {
        mockMvc.perform(postAs(hero("/revert/" + pendingByMember), editorCookie(editor)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(postAs(hero("/revert/" + rejectedByStranger), editorCookie(editor)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void revert_kilitliSayfada_editor403_moderatorYapar() throws Exception {
        jdbc.update("update wiki_pages set locked = true where id = ?", page.id());

        mockMvc.perform(postAs(hero("/revert/" + page.revisionId()), editorCookie(editor)))
                .andExpect(status().isForbidden());
        mockMvc.perform(postAs(hero("/revert/" + page.revisionId()), moderatorCookie(editor)))
                .andExpect(status().is3xxRedirection());
    }

    // ---- lock / delete

    @Test
    void kilitle_yalnizModeratorVeAdmin() throws Exception {
        Cookie user = userCookie(member);
        Cookie reviewer = editorCookie(editor);

        mockMvc.perform(postAs(hero("/lock"), user)).andExpect(status().isForbidden());
        mockMvc.perform(postAs(hero("/lock"), reviewer)).andExpect(status().isForbidden());
        mockMvc.perform(postAs(hero("/lock"), null)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        assertThat(count("select count(*) from wiki_pages where id = ? and locked", page.id())).isZero();

        mockMvc.perform(postAs(hero("/lock"), moderatorCookie(editor)))
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/hero?notice=locked"));
        assertThat(count("select count(*) from wiki_pages where id = ? and locked", page.id())).isEqualTo(1);

        mockMvc.perform(postAs(hero("/unlock"), reviewer)).andExpect(status().isForbidden());
        mockMvc.perform(postAs(hero("/unlock"), adminRoleCookie(editor)))
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki/hero?notice=unlocked"));
        assertThat(count("select count(*) from wiki_pages where id = ? and locked", page.id())).isZero();
    }

    @Test
    void kilitleSil_csrfTokenSiz403() throws Exception {
        mockMvc.perform(post(hero("/lock")).cookie(moderatorCookie(editor))).andExpect(status().isForbidden());
        mockMvc.perform(post(hero("/unlock")).cookie(moderatorCookie(editor))).andExpect(status().isForbidden());
        mockMvc.perform(post(hero("/delete")).cookie(adminRoleCookie(editor))).andExpect(status().isForbidden());

        assertThat(pageStatus(page.id())).isEqualTo("PUBLISHED");
        assertThat(count("select count(*) from wiki_pages where id = ? and locked", page.id())).isZero();
    }

    @Test
    void kilitliSayfa_sayfadaKilitIpucuGosterilir() throws Exception {
        jdbc.update("update wiki_pages set locked = true where id = ?", page.id());

        assertThat(getBody(hero(""), userCookie(member))).contains("Locked: only moderators can edit");
        assertThat(getBody(hero(""), moderatorCookie(editor))).doesNotContain("Locked: only moderators can edit");
    }

    @Test
    void sil_yalnizModeratorVeAdmin_softDelete_sayfaGizlenir() throws Exception {
        mockMvc.perform(postAs(hero("/delete"), userCookie(member))).andExpect(status().isForbidden());
        mockMvc.perform(postAs(hero("/delete"), editorCookie(editor))).andExpect(status().isForbidden());
        assertThat(pageStatus(page.id())).isEqualTo("PUBLISHED");

        mockMvc.perform(postAs(hero("/delete"), moderatorCookie(editor)))
                .andExpect(redirectedUrl("/games/" + wiki.slug() + "/wiki?notice=deleted"));

        assertThat(pageStatus(page.id())).isEqualTo("DELETED");
        assertThat(revisionCount(page.id())).isEqualTo(4);
        mockMvc.perform(get(hero(""))).andExpect(status().isNotFound());
        mockMvc.perform(get(hero("/history"))).andExpect(status().isNotFound());
        mockMvc.perform(postAs(hero("/delete"), adminRoleCookie(editor))).andExpect(status().isNotFound());
        assertThat(getBody(wiki.url(), null)).doesNotContain(">Hero<");
    }

    @Test
    void kilitleSil_olmayanSayfa404_bekleyenSayfaKilitlenemez() throws Exception {
        pendingPage(wiki, "fresh", "Fresh", "x", member.id());

        mockMvc.perform(postAs(wiki.pageUrl("nothing") + "/lock", moderatorCookie(editor)))
                .andExpect(status().isNotFound());
        mockMvc.perform(postAs(wiki.pageUrl("nothing") + "/delete", moderatorCookie(editor)))
                .andExpect(status().isNotFound());
        mockMvc.perform(postAs(wiki.pageUrl("fresh") + "/lock", moderatorCookie(editor)))
                .andExpect(status().isNotFound());
    }
}
