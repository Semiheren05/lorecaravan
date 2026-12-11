package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.semiheren.lorecaravan.wiki.WikiRevisionReviewed;

/** The approval queue: access, approve, reject, review page, races. */
@RecordApplicationEvents
class WikiQueueTests extends WikiIntegrationTestBase {

    @Autowired ApplicationEvents events;

    private Wiki wiki;
    private TestUser author;
    private TestUser editor;
    private Cookie editorCookie;

    @BeforeEach
    void setUp() {
        wiki = createWiki();
        author = createActiveUser();
        editor = createActiveUser();
        editorCookie = editorCookie(editor);
    }

    private MockHttpServletRequestBuilder approve(long revisionId, Cookie cookie) {
        return approve(revisionId, cookie, versionOf(revisionId));
    }

    private MockHttpServletRequestBuilder approve(long revisionId, Cookie cookie, int version) {
        return postAs("/wiki/queue/" + revisionId + "/approve", cookie).param("version", String.valueOf(version));
    }

    private MockHttpServletRequestBuilder reject(long revisionId, Cookie cookie, String reason, String note) {
        MockHttpServletRequestBuilder request = postAs("/wiki/queue/" + revisionId + "/reject", cookie)
                .param("version", String.valueOf(versionOf(revisionId)));
        if (reason != null) {
            request.param("rejectReason", reason);
        }
        if (note != null) {
            request.param("reviewNote", note);
        }
        return request;
    }

    /** A published page and a pending edit of it by the author. */
    private record Edit(Page page, long revisionId) {
    }

    private Edit pendingEdit(String content) {
        Page page = publishedPage(wiki, "hero-" + unique(), "Hero", "original", editor.id());
        long revision = pendingRevision(page, author.id(), page.revisionId(), "Hero", content);
        return new Edit(page, revision);
    }

    // ---- access

    @Test
    void kuyruk_anonimLogin_userForbidden_reviewerlar200() throws Exception {
        mockMvc.perform(get("/wiki/queue")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/login*"));
        mockMvc.perform(get("/wiki/queue").cookie(userCookie(author))).andExpect(status().isForbidden());
        mockMvc.perform(get("/wiki/queue").cookie(cookieWithRoles(author, "DEVELOPER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/wiki/queue").cookie(editorCookie)).andExpect(status().isOk());
        mockMvc.perform(get("/wiki/queue").cookie(moderatorCookie(author))).andExpect(status().isOk());
        mockMvc.perform(get("/wiki/queue").cookie(adminRoleCookie(author))).andExpect(status().isOk());
    }

    @Test
    void kuyrukIslemleri_userVeAnonimIcinKapali() throws Exception {
        Edit edit = pendingEdit("proposal");

        mockMvc.perform(approve(edit.revisionId(), userCookie(author))).andExpect(status().isForbidden());
        mockMvc.perform(reject(edit.revisionId(), userCookie(author), "OTHER", null)).andExpect(status().isForbidden());
        mockMvc.perform(get("/wiki/queue/" + edit.revisionId()).cookie(userCookie(author)))
                .andExpect(status().isForbidden());
        mockMvc.perform(approve(edit.revisionId(), null)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(revisionStatus(edit.revisionId())).isEqualTo("PENDING");
    }

    @Test
    void onayCsrfTokenSiz_403() throws Exception {
        Edit edit = pendingEdit("proposal");

        mockMvc.perform(post("/wiki/queue/" + edit.revisionId() + "/approve").cookie(editorCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/wiki/queue/" + edit.revisionId() + "/reject").cookie(editorCookie)
                .param("rejectReason", "OTHER")).andExpect(status().isForbidden());

        assertThat(revisionStatus(edit.revisionId())).isEqualTo("PENDING");
    }

    @Test
    void kuyruk_bekleyenleriEskidenYeniyeListeler_digerOyunuSuzer() throws Exception {
        Edit edit = pendingEdit("proposal");
        Wiki otherWiki = createWiki();
        Page otherPage = publishedPage(otherWiki, "other", "Other Wiki Page", "x", editor.id());
        pendingRevision(otherPage, author.id(), otherPage.revisionId(), "Other Wiki Page", "y");

        String all = getBody("/wiki/queue", editorCookie);
        String filtered = getBody("/wiki/queue?game=" + wiki.slug(), editorCookie);

        assertThat(all).contains("Hero").contains("Other Wiki Page");
        assertThat(filtered).contains("Hero").doesNotContain("Other Wiki Page");
        assertThat(filtered).contains("/wiki/queue/" + edit.revisionId());
    }

    @Test
    void kuyruk_taslakOyununRevizyonlariListelenmez_silinmisSayfalarDa() throws Exception {
        long draftId = createGame("draft-" + unique(), "Draft Q", "DRAFT");
        Wiki draft = new Wiki(draftId, "x", "Draft Q");
        Page page = publishedPage(draft, "d", "Draft Queue Page", "x", editor.id());
        pendingRevision(page, author.id(), page.revisionId(), "Draft Queue Page", "y");
        long deleted = insertPage(wiki, "del", "Deleted Queue Page", "DELETED", false);
        insertRevision(deleted, author.id(), null, "Deleted Queue Page", "z", "PENDING");

        String body = getBody("/wiki/queue", editorCookie);

        assertThat(body).doesNotContain("Draft Queue Page").doesNotContain("Deleted Queue Page");
    }

    @Test
    void bosKuyruk_mesajGosterir() throws Exception {
        assertThat(getBody("/wiki/queue?game=" + wiki.slug(), editorCookie)).contains("Nothing to review.");
    }

    @Test
    void kuyrukParametreleri_sacmaysa_500Vermez() throws Exception {
        mockMvc.perform(get("/wiki/queue?page=abc&game=%25%25").cookie(editorCookie)).andExpect(status().isOk());
        mockMvc.perform(get("/wiki/queue?page=-5").cookie(editorCookie)).andExpect(status().isOk());
    }

    // ---- approve

    @Test
    void onayla_sayfaGuncellenir_kategorilerUretilir_yazarKazanir2Itibar_olayYayinlanir() throws Exception {
        Edit edit = pendingEdit("Changed text [[Category:Heroes]] [[Category:Lore]]");
        jdbc.update("insert into wiki_page_categories (page_id, category_slug, category_name) values (?, 'stale', "
                + "'Stale')", edit.page().id());
        long before = reputationOf(author);

        mockMvc.perform(approve(edit.revisionId(), editorCookie)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/wiki/queue?notice=approved"));

        assertThat(revisionStatus(edit.revisionId())).isEqualTo("APPROVED");
        assertThat(currentRevisionOf(edit.page().id())).isEqualTo(edit.revisionId());
        assertThat(categorySlugs(edit.page().id())).containsExactly("heroes", "lore");
        assertThat(reputationOf(author)).isEqualTo(before + 2);
        assertThat(count("select count(*) from wiki_revisions where id = ? and reviewer_id = ? "
                + "and reviewed_at is not null", edit.revisionId(), editor.id())).isEqualTo(1);
        List<WikiRevisionReviewed> published = events.stream(WikiRevisionReviewed.class).toList();
        assertThat(published).hasSize(1);
        assertThat(published.get(0).approved()).isTrue();
        assertThat(published.get(0).revisionId()).isEqualTo(edit.revisionId());
        assertThat(published.get(0).authorId()).isEqualTo(author.id());
        assertThat(published.get(0).reviewerId()).isEqualTo(editor.id());
        assertThat(getBody(wiki.pageUrl(edit.page().slug()), null)).contains("Changed text");
    }

    @Test
    void yeniSayfaOnaylanir_yayinlanirVeHerkeseAcilir() throws Exception {
        Page page = pendingPage(wiki, "fresh", "Fresh Page", "fresh body", author.id());
        mockMvc.perform(get(wiki.pageUrl("fresh"))).andExpect(status().isNotFound());

        mockMvc.perform(approve(page.revisionId(), editorCookie)).andExpect(redirectedUrl("/wiki/queue?notice=approved"));

        assertThat(pageStatus(page.id())).isEqualTo("PUBLISHED");
        assertThat(currentRevisionOf(page.id())).isEqualTo(page.revisionId());
        assertThat(getBody(wiki.pageUrl("fresh"), null)).contains("fresh body");
        assertThat(getBody(wiki.url(), null)).contains("Fresh Page");
    }

    @Test
    void duzenlemeBaslikDegistirirse_onayladaSayfaBasligiGuncellenir() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "x", editor.id());
        long revision = pendingRevision(page, author.id(), page.revisionId(), "Hero Of Old", "x2");

        mockMvc.perform(approve(revision, editorCookie)).andExpect(status().is3xxRedirection());

        assertThat(jdbc.queryForObject("select title from wiki_pages where id = ?", String.class, page.id()))
                .isEqualTo("Hero Of Old");
        assertThat(jdbc.queryForObject("select slug from wiki_pages where id = ?", String.class, page.id()))
                .isEqualTo("hero");
    }

    @Test
    void kendiRevizyonunuOnaylamak_403_degismez() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "x", author.id());
        long own = pendingRevision(page, editor.id(), page.revisionId(), "Hero", "mine");
        long before = reputationOf(editor);

        mockMvc.perform(approve(own, editorCookie)).andExpect(status().isForbidden());

        assertThat(revisionStatus(own)).isEqualTo("PENDING");
        assertThat(reputationOf(editor)).isEqualTo(before);
        assertThat(events.stream(WikiRevisionReviewed.class).count()).isZero();
    }

    @Test
    void ikinciOnay_alreadyReviewed_500DegilVeItibarBirKezVerilir() throws Exception {
        Edit edit = pendingEdit("proposal");
        long before = reputationOf(author);

        mockMvc.perform(approve(edit.revisionId(), editorCookie)).andExpect(redirectedUrl("/wiki/queue?notice=approved"));
        mockMvc.perform(approve(edit.revisionId(), moderatorCookie(createActiveUser())))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/wiki/queue?notice=reviewed"));

        assertThat(reputationOf(author)).isEqualTo(before + 2);
        assertThat(events.stream(WikiRevisionReviewed.class).count()).isEqualTo(1);
        assertThat(getBody("/wiki/queue?notice=reviewed", editorCookie)).contains("already reviewed");
    }

    @Test
    void onaylanmisRevizyonuReddetmek_reviewedBildirimi() throws Exception {
        Edit edit = pendingEdit("proposal");
        mockMvc.perform(approve(edit.revisionId(), editorCookie));

        mockMvc.perform(reject(edit.revisionId(), editorCookie, "OTHER", null))
                .andExpect(redirectedUrl("/wiki/queue?notice=reviewed"));

        assertThat(revisionStatus(edit.revisionId())).isEqualTo("APPROVED");
    }

    @Test
    void esZamanliIkiOnay_yalnizBiriBasarili_itibarYalnizBirKezArtar() throws Exception {
        Edit edit = pendingEdit("race proposal");
        TestUser second = createActiveUser();
        Cookie first = editorCookie;
        Cookie secondCookie = editorCookie(second);
        long before = reputationOf(author);

        List<String> locations = runConcurrently(
                () -> mockMvc.perform(approve(edit.revisionId(), first)).andReturn().getResponse()
                        .getHeader("Location"),
                () -> mockMvc.perform(approve(edit.revisionId(), secondCookie)).andReturn().getResponse()
                        .getHeader("Location"));

        assertThat(locations).containsExactlyInAnyOrder("/wiki/queue?notice=approved",
                "/wiki/queue?notice=reviewed");
        assertThat(reputationOf(author)).isEqualTo(before + 2);
        assertThat(revisionStatus(edit.revisionId())).isEqualTo("APPROVED");
        assertThat(currentRevisionOf(edit.page().id())).isEqualTo(edit.revisionId());
    }

    @Test
    void esZamanliOnayVeRed_birKararKalir() throws Exception {
        Edit edit = pendingEdit("race proposal");
        TestUser second = createActiveUser();
        Cookie secondCookie = editorCookie(second);
        long before = reputationOf(author);

        List<String> locations = runConcurrently(
                () -> mockMvc.perform(approve(edit.revisionId(), editorCookie)).andReturn().getResponse()
                        .getHeader("Location"),
                () -> mockMvc.perform(reject(edit.revisionId(), secondCookie, "LOW_QUALITY", null)).andReturn()
                        .getResponse().getHeader("Location"));

        assertThat(locations).contains("/wiki/queue?notice=reviewed");
        String status = revisionStatus(edit.revisionId());
        assertThat(status).isIn("APPROVED", "REJECTED");
        assertThat(reputationOf(author)).isEqualTo(status.equals("APPROVED") ? before + 2 : before);
    }

    @SafeVarargs
    private static List<String> runConcurrently(Callable<String>... tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.length);
        try {
            CountDownLatch ready = new CountDownLatch(tasks.length);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<String>> futures = new ArrayList<>();
            for (Callable<String> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            ready.await(10, TimeUnit.SECONDS);
            go.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void olmayanVeSayiOlmayanRevizyon_404() throws Exception {
        mockMvc.perform(approve(987654321L, editorCookie)).andExpect(status().isNotFound());
        mockMvc.perform(reject(987654321L, editorCookie, "OTHER", null)).andExpect(status().isNotFound());
        mockMvc.perform(get("/wiki/queue/987654321").cookie(editorCookie)).andExpect(status().isNotFound());
        mockMvc.perform(get("/wiki/queue/abc").cookie(editorCookie)).andExpect(status().isNotFound());
        mockMvc.perform(postAs("/wiki/queue/abc/approve", editorCookie)).andExpect(status().isNotFound());
    }

    // ---- reject

    @Test
    void reddet_copiedContent_revizyonRejectedOlur_sayfaVeItibarDegismez() throws Exception {
        Edit edit = pendingEdit("copied text");
        long before = reputationOf(author);

        mockMvc.perform(reject(edit.revisionId(), editorCookie, "COPIED_CONTENT", "from another wiki"))
                .andExpect(redirectedUrl("/wiki/queue?notice=rejected"));

        assertThat(revisionStatus(edit.revisionId())).isEqualTo("REJECTED");
        assertThat(count("select count(*) from wiki_revisions where id = ? and reject_reason = 'COPIED_CONTENT' "
                + "and review_note = 'from another wiki' and reviewer_id = ?", edit.revisionId(), editor.id()))
                .isEqualTo(1);
        assertThat(pageStatus(edit.page().id())).isEqualTo("PUBLISHED");
        assertThat(currentRevisionOf(edit.page().id())).isEqualTo(edit.page().revisionId());
        assertThat(reputationOf(author)).isEqualTo(before);
        List<WikiRevisionReviewed> published = events.stream(WikiRevisionReviewed.class).toList();
        assertThat(published).hasSize(1);
        assertThat(published.get(0).approved()).isFalse();
        assertThat(published.get(0).rejectReason()).isEqualTo("COPIED_CONTENT");
        assertThat(published.get(0).reviewNote()).isEqualTo("from another wiki");
    }

    @Test
    void yeniSayfaninIlkRevizyonuReddedilince_sayfaDeleted() throws Exception {
        Page page = pendingPage(wiki, "fresh", "Fresh", "copied", author.id());

        mockMvc.perform(reject(page.revisionId(), editorCookie, "COPIED_CONTENT", null))
                .andExpect(redirectedUrl("/wiki/queue?notice=rejected"));

        assertThat(pageStatus(page.id())).isEqualTo("DELETED");
        mockMvc.perform(get(wiki.pageUrl("fresh"))).andExpect(status().isNotFound());
        mockMvc.perform(get(wiki.pageUrl("fresh")).cookie(userCookie(author))).andExpect(status().isNotFound());
    }

    @Test
    void redGerekcesiYok_formHatasi_revizyonPendingKalir() throws Exception {
        Edit edit = pendingEdit("proposal");

        String body = mockMvc.perform(reject(edit.revisionId(), editorCookie, null, "note"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("Choose a reason");
        assertThat(revisionStatus(edit.revisionId())).isEqualTo("PENDING");
    }

    @Test
    void redGerekcesiGecersiz_veyaBos_formHatasi() throws Exception {
        Edit edit = pendingEdit("proposal");

        mockMvc.perform(reject(edit.revisionId(), editorCookie, "FOO", null)).andExpect(status().isOk());
        mockMvc.perform(reject(edit.revisionId(), editorCookie, "", null)).andExpect(status().isOk());
        mockMvc.perform(reject(edit.revisionId(), editorCookie, "copied_content", null)).andExpect(status().isOk());

        assertThat(revisionStatus(edit.revisionId())).isEqualTo("PENDING");
    }

    @Test
    void redNotu500KarakterSinirli() throws Exception {
        Edit edit = pendingEdit("proposal");

        mockMvc.perform(reject(edit.revisionId(), editorCookie, "OTHER", "n".repeat(501))).andExpect(status().isOk());
        assertThat(revisionStatus(edit.revisionId())).isEqualTo("PENDING");

        mockMvc.perform(reject(edit.revisionId(), editorCookie, "OTHER", "n".repeat(500)))
                .andExpect(status().is3xxRedirection());
        assertThat(revisionStatus(edit.revisionId())).isEqualTo("REJECTED");
    }

    @Test
    void tumRedGerekceleri_kabulEdilir() throws Exception {
        for (String reason : new String[] {"COPIED_CONTENT", "LOW_QUALITY", "VANDALISM", "OTHER"}) {
            Edit edit = pendingEdit("proposal " + reason);

            mockMvc.perform(reject(edit.revisionId(), editorCookie, reason, null))
                    .andExpect(redirectedUrl("/wiki/queue?notice=rejected"));

            assertThat(revisionStatus(edit.revisionId())).isEqualTo("REJECTED");
        }
    }

    // ---- review page

    @Test
    void incelemeSayfasi_degisiklikleriGosterir_karar_formlariVar() throws Exception {
        Edit edit = pendingEdit("brand new words");

        String body = getBody("/wiki/queue/" + edit.revisionId(), editorCookie);

        assertThat(body).contains("brand new words").contains("/approve").contains("/reject")
                .contains("rejectReason");
        assertThat(body).doesNotContain("The page changed since this edit was made");
    }

    @Test
    void baseGuncelDegilse_incelemeSayfasindaUyariVar() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "v1", editor.id());
        long proposal = pendingRevision(page, author.id(), page.revisionId(), "Hero", "proposal on v1");
        approvedRevision(page, editor.id(), "Hero", "v2 landed meanwhile");

        String body = getBody("/wiki/queue/" + proposal, editorCookie);

        assertThat(body).contains("The page changed since this edit was made").contains("v2 landed meanwhile");
    }

    @Test
    void incelemeSayfasi_kendiRevizyonundaKararFormuYok() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "v1", author.id());
        long own = pendingRevision(page, editor.id(), page.revisionId(), "Hero", "mine");

        String body = getBody("/wiki/queue/" + own, editorCookie);

        assertThat(body).contains("You cannot review your own edit.").doesNotContain("/approve");
    }

    @Test
    void incelemeSayfasi_kararVerilmisRevizyondaBilgiVerir() throws Exception {
        Edit edit = pendingEdit("proposal");
        mockMvc.perform(reject(edit.revisionId(), editorCookie, "VANDALISM", "bad edit"));

        String body = getBody("/wiki/queue/" + edit.revisionId(), editorCookie);

        assertThat(body).contains("This edit was already reviewed.").contains("bad edit").doesNotContain("/approve");
    }

    @Test
    void incelemeSayfasi_xssMetniKacirir() throws Exception {
        Page page = publishedPage(wiki, "hero", "Hero", "v1", editor.id());
        long proposal = pendingRevision(page, author.id(), page.revisionId(), "Hero",
                "<script>alert(1)</script>\n[x](javascript:alert(1))");

        String body = getBody("/wiki/queue/" + proposal, editorCookie);

        assertThat(body).doesNotContain("<script>alert(1)").doesNotContain("href=\"javascript");
        assertThat(body).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
    }

    @Test
    void silinmisSayfaninRevizyonu_incelemede404() throws Exception {
        Page page = pendingPage(wiki, "gone", "Gone", "x", author.id());
        jdbc.update("update wiki_pages set status = 'DELETED' where id = ?", page.id());

        mockMvc.perform(get("/wiki/queue/" + page.revisionId()).cookie(editorCookie)).andExpect(status().isNotFound());
    }

    @Test
    void csrfliPostGecerli_ornekIstegi() throws Exception {
        Edit edit = pendingEdit("proposal");

        mockMvc.perform(post("/wiki/queue/" + edit.revisionId() + "/approve").with(csrf()).cookie(editorCookie))
                .andExpect(status().is3xxRedirection());
    }
}
