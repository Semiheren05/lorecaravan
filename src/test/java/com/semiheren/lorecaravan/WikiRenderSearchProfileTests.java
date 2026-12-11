package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Rendering of wiki syntax, categories, search and the profile contributions. */
class WikiRenderSearchProfileTests extends WikiIntegrationTestBase {

    private Wiki wiki;
    private TestUser author;

    @BeforeEach
    void setUp() {
        wiki = createWiki();
        author = createActiveUser();
    }

    // ---- render

    @Test
    void sayfaIciLinkler_varOlanSayfayaGider_olmayanWikiMissingOlur() throws Exception {
        publishedPage(wiki, "other-page", "Other Page", "x", author.id());
        publishedPage(wiki, "home", "Home", "See [[Other Page]], [[Other Page|the alias]] and [[Missing One]].",
                author.id());

        String body = getBody(wiki.pageUrl("home"), null);

        assertThat(body).contains("<a href=\"/games/" + wiki.slug() + "/wiki/other-page\"")
                .contains(">Other Page</a>").contains(">the alias</a>");
        assertThat(body).contains("/games/" + wiki.slug() + "/wiki/new?title&#61;Missing&#43;One")
                .contains("class=\"wiki-missing\"").contains(">Missing One</a>");
        assertThat(body.split("class=\"wiki-missing\"", -1)).hasSize(2);
    }

    @Test
    void bekleyenVeSilinmisSayfalarinLinkleri_missingSayilir() throws Exception {
        pendingPage(wiki, "waiting", "Waiting", "x", author.id());
        long deleted = insertPage(wiki, "gone", "Gone", "DELETED", false);
        insertRevision(deleted, author.id(), null, "Gone", "x", "APPROVED");
        publishedPage(wiki, "home", "Home", "[[Waiting]] [[Gone]]", author.id());

        String body = getBody(wiki.pageUrl("home"), null);

        assertThat(body.split("class=\"wiki-missing\"", -1)).hasSize(3);
    }

    @Test
    void baslikBuyukKucukHarfVeBosluktanBagimsiz_ayniSayfayaGider() throws Exception {
        publishedPage(wiki, "elder-scrolls", "Elder Scrolls", "x", author.id());
        publishedPage(wiki, "home", "Home", "[[  elder    SCROLLS ]]", author.id());

        assertThat(getBody(wiki.pageUrl("home"), null)).contains("/wiki/elder-scrolls\"")
                .doesNotContain("wiki-missing");
    }

    @Test
    void kodBloklarindakiWikiSozdizimi_donusmez() throws Exception {
        publishedPage(wiki, "home", "Home", "`[[Inline]]`\n\n```\n[[Fenced]]\n```\n", author.id());

        String body = getBody(wiki.pageUrl("home"), null);

        assertThat(body).contains("[[Inline]]").contains("[[Fenced]]").doesNotContain("wiki-missing");
    }

    @Test
    void ozelKarakterliBasliklar_guvenliLinkUretir() throws Exception {
        publishedPage(wiki, "home", "Home", "[[a]b]] [[x*y(z)]] [[<script>alert(7)</script>]]", author.id());

        String body = getBody(wiki.pageUrl("home"), null);

        assertThat(body).doesNotContain("<script>alert(7)");
        assertThat(body).contains("wiki-missing");
    }

    @Test
    void javascriptEnjeksiyonDenemesi_sayfadaCalisanLinkOlusmaz() throws Exception {
        publishedPage(wiki, "home", "Home",
                "[[x|y](javascript:alert(1))]] [[Foo|a](javascript:alert(2))]] [z](javascript:alert(3))",
                author.id());

        String body = getBody(wiki.pageUrl("home"), null).toLowerCase();

        assertThat(body).doesNotContain("href=\"javascript");
    }

    @Test
    void icerikteXssDenemeleri_ciktidaYok() throws Exception {
        publishedPage(wiki, "home", "Home",
                "<script>alert(1)</script>\n<img src=x onerror=alert(2)>\n<a href=\"javascript:alert(3)\">k</a>\n"
                        + "<iframe src=\"https://evil.example\"></iframe>\n[m](data:text/html;base64,AAAA)\n"
                        + "<div onclick=\"alert(4)\">d</div>",
                author.id());

        String body = getBody(wiki.pageUrl("home"), null);

        assertThat(body).doesNotContain("<script>alert(1)").doesNotContain("<img src=x")
                .doesNotContain("href=\"javascript").doesNotContain("<iframe").doesNotContain("onclick=\"alert")
                .doesNotContain("href=\"data:");
    }

    @Test
    void basliktaXss_sayfadaVeKategoriVeListedeKacirilir() throws Exception {
        publishedPage(wiki, "x", "<img src=x onerror=alert(5)>", "[[Category:<b>bold</b>]]", author.id());
        jdbc.update("insert into wiki_page_categories (page_id, category_slug, category_name) "
                + "select id, 'bold', '<b>bold</b>' from wiki_pages where game_id = ? and slug = 'x'", wiki.gameId());

        assertThat(getBody(wiki.pageUrl("x"), null)).doesNotContain("<img src=x");
        assertThat(getBody(wiki.url(), null)).doesNotContain("<img src=x").doesNotContain("<b>bold</b>");
        assertThat(getBody(wiki.url() + "/category/bold", null)).doesNotContain("<img src=x")
                .doesNotContain("<b>bold</b>");
    }

    // ---- categories

    @Test
    void kategoriSayfasi_ilgiliSayfalariListeler_digerleriniDegil() throws Exception {
        long heroes = publishedPage(wiki, "a-hero", "A Hero", "x", author.id()).id();
        long villains = publishedPage(wiki, "a-villain", "A Villain", "x", author.id()).id();
        jdbc.update("insert into wiki_page_categories values (?, 'heroes', 'Heroes')", heroes);
        jdbc.update("insert into wiki_page_categories values (?, 'villains', 'Villains')", villains);

        String body = getBody(wiki.url() + "/category/heroes", null);

        assertThat(body).contains("A Hero").contains("Heroes").doesNotContain("A Villain");
        assertThat(getBody(wiki.url(), null)).contains("Heroes").contains("Villains");
    }

    @Test
    void kategoriSayfasi_yayindaOlmayanSayfayiGostermez() throws Exception {
        Page pending = pendingPage(wiki, "waiting", "Waiting Hero", "x", author.id());
        jdbc.update("insert into wiki_page_categories values (?, 'heroes', 'Heroes')", pending.id());

        mockMvc.perform(get(wiki.url() + "/category/heroes")).andExpect(status().isNotFound());
    }

    @Test
    void olmayanKategori_404_baskaOyununKategorisiDe() throws Exception {
        Wiki other = createWiki();
        long id = publishedPage(other, "p", "P", "x", author.id()).id();
        jdbc.update("insert into wiki_page_categories values (?, 'foreign', 'Foreign')", id);

        mockMvc.perform(get(wiki.url() + "/category/nothing")).andExpect(status().isNotFound());
        mockMvc.perform(get(wiki.url() + "/category/foreign")).andExpect(status().isNotFound());
    }

    @Test
    void kategoriEtiketleri_sayfadaLinkOlarakGorunur() throws Exception {
        TestUser editor = createActiveUser();

        mockMvc.perform(wikiForm(wiki.url() + "/new", editorCookie(editor), "Cat Page",
                "Body text\n\n[[Category:Lore Books]]")).andExpect(status().is3xxRedirection());

        String body = getBody(wiki.pageUrl("cat-page"), null);
        assertThat(body).contains("/wiki/category/lore-books").contains("Lore Books").doesNotContain("[[Category");
        assertThat(getBody(wiki.url() + "/category/lore-books", null)).contains("Cat Page");
    }

    @Test
    void kategoriKaldirilirsa_onaylanmisDuzenlemeyleListedenCikar() throws Exception {
        TestUser editor = createActiveUser();
        mockMvc.perform(wikiForm(wiki.url() + "/new", editorCookie(editor), "Cat Page", "Body\n[[Category:Temp]]"));
        mockMvc.perform(get(wiki.url() + "/category/temp")).andExpect(status().isOk());

        mockMvc.perform(wikiForm(wiki.pageUrl("cat-page") + "/edit", editorCookie(editor), "Cat Page", "Body only"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get(wiki.url() + "/category/temp")).andExpect(status().isNotFound());
    }

    // ---- search

    private String search(String q) throws Exception {
        return mockMvc.perform(get(wiki.url()).param("q", q)).andReturn().getResponse().getContentAsString();
    }

    private void searchPages() {
        publishedPage(wiki, "percent", "100% Complete", "x", author.id());
        publishedPage(wiki, "hundred", "100 Percent Done", "x", author.id());
        publishedPage(wiki, "under", "a_b", "x", author.id());
        publishedPage(wiki, "axb", "axb", "x", author.id());
        publishedPage(wiki, "bang", "Hello! World", "x", author.id());
        publishedPage(wiki, "hello", "Hello World", "x", author.id());
    }

    @Test
    void arama_basliktaBuyukKucukHarfDuyarsiz() throws Exception {
        searchPages();

        String body = search("PERCENT");

        assertThat(body).contains("100 Percent Done").doesNotContain("100% Complete").doesNotContain("axb");
    }

    @Test
    void arama_yuzdeKarakteri_literalAranir() throws Exception {
        searchPages();

        String body = search("%");

        assertThat(body).contains("100% Complete").doesNotContain("100 Percent Done").doesNotContain("axb");
    }

    @Test
    void arama_altCizgiKarakteri_literalAranir() throws Exception {
        searchPages();

        String body = search("a_b");

        assertThat(body).contains("a_b").doesNotContain(">axb<");
    }

    @Test
    void arama_unlemKacisKarakteri_literalAranir() throws Exception {
        searchPages();

        String body = search("hello!");

        assertThat(body).contains("Hello! World").doesNotContain(">Hello World<");
    }

    @Test
    void arama_hicbirSeyBulunmazsa_200_cokUzunSorguda500Yok() throws Exception {
        searchPages();

        mockMvc.perform(get(wiki.url() + "?q=zzzzzz")).andExpect(status().isOk());
        mockMvc.perform(get(wiki.url() + "?q=" + "x".repeat(5000))).andExpect(status().isOk());
        mockMvc.perform(get(wiki.url()).param("page", "abc").param("q", "%\u0027\"\\")).andExpect(status().isOk());
    }

    @Test
    void arama_nulKarakteri_500Vermez() throws Exception {
        // the NUL filter answers 400 before the request reaches the controller
        mockMvc.perform(get(wiki.url()).param("q", "a\u0000b")).andExpect(status().isBadRequest());
        mockMvc.perform(get(java.net.URI.create(wiki.url() + "?q=%00"))).andExpect(status().isBadRequest());
    }

    @Test
    void arama_sorguSayfadaKacirilir() throws Exception {
        String body = search("\"><script>alert(9)</script>");

        assertThat(body).doesNotContain("<script>alert(9)");
    }

    @Test
    void arama_baskaOyununSayfalariniGetirmez() throws Exception {
        Wiki other = createWiki();
        publishedPage(other, "elsewhere", "Elsewhere Page", "x", author.id());
        publishedPage(wiki, "here", "Here Page", "x", author.id());

        String body = search("page");

        assertThat(body).contains("Here Page").doesNotContain("Elsewhere Page");
    }

    @Test
    void liste_50SayfadanSonrasiIkinciSayfada() throws Exception {
        for (int i = 0; i < 55; i++) {
            publishedPage(wiki, "p" + String.format("%02d", i), "Page " + String.format("%02d", i), "x", author.id());
        }

        assertThat(getBody(wiki.url(), null)).contains("Page 00").contains("Page 49").doesNotContain("Page 50");
        assertThat(getBody(wiki.url() + "?page=1", null)).contains("Page 50").contains("Page 54")
                .doesNotContain("Page 00");
    }

    // ---- profile

    @Test
    void profil_onayliKatkilariGosterir_digerleriniGostermez() throws Exception {
        Wiki draftGameWiki = new Wiki(createGame("draft-" + unique(), "Draft Profile Game", "DRAFT"), "x", "x");
        TestUser someone = createActiveUser();

        publishedPage(wiki, "visible", "Visible Contribution", "x", author.id());
        publishedPage(draftGameWiki, "hidden-game", "Hidden Game Page", "x", author.id());
        Page foreignPage = publishedPage(wiki, "foreign", "Foreign Pending Page", "x", someone.id());
        pendingRevision(foreignPage, author.id(), foreignPage.revisionId(), "Foreign Pending Page", "y");
        Page rejectedPage = publishedPage(wiki, "rejected", "Rejected Page", "x", someone.id());
        insertRevision(rejectedPage.id(), author.id(), rejectedPage.revisionId(), "Rejected Page", "z", "REJECTED");
        pendingPage(wiki, "new-pending", "New Pending Page", "x", author.id());
        long deleted = insertPage(wiki, "deleted", "Deleted Page", "DELETED", false);
        insertRevision(deleted, author.id(), null, "Deleted Page", "x", "APPROVED");

        String body = getBody("/u/" + author.username() + "/wiki", null);

        assertThat(body).contains("Visible Contribution").contains("Approved wiki edits: 1");
        assertThat(body).doesNotContain("Hidden Game Page").doesNotContain("Foreign Pending Page")
                .doesNotContain("Rejected Page").doesNotContain("New Pending Page").doesNotContain("Deleted Page");
    }

    @Test
    void profil_katkisiOlmayanKullanici_bosMesaj() throws Exception {
        assertThat(getBody("/u/" + author.username() + "/wiki", null)).contains("No wiki edits yet.");
    }

    @Test
    void profil_htmxFragment_yalnizListe() throws Exception {
        publishedPage(wiki, "visible", "Visible Contribution", "x", author.id());

        String fragment = mockMvc.perform(get("/u/" + author.username() + "/wiki").header("HX-Request", "true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(fragment).contains("Visible Contribution").doesNotContain("<html");
    }

    @Test
    void profil_olmayanVeAskidaKullanici_404() throws Exception {
        mockMvc.perform(get("/u/nobody" + unique() + "/wiki")).andExpect(status().isNotFound());
        TestUser suspended = createUser(true, "SUSPENDED");
        mockMvc.perform(get("/u/" + suspended.username() + "/wiki")).andExpect(status().isNotFound());
    }

    @Test
    void profil_ayniSayfadakiBirdenCokOnayliDuzenleme_tekSatirdaToplanir() throws Exception {
        Page page = publishedPage(wiki, "multi", "Multi Page", "v1", author.id());
        approvedRevision(page, author.id(), "Multi Page", "v2");
        approvedRevision(page, author.id(), "Multi Page", "v3");

        String body = getBody("/u/" + author.username() + "/wiki", null);

        assertThat(body.split("Multi Page", -1)).hasSize(2);
        assertThat(body).contains("Approved wiki edits: 3");
    }
}
