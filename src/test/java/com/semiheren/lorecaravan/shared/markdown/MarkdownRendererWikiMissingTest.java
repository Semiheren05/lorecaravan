package com.semiheren.lorecaravan.shared.markdown;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The wiki-missing class: only links to the "create wiki page" form get it. */
class MarkdownRendererWikiMissingTest {

    private final MarkdownRenderer renderer = new MarkdownRenderer();

    @ParameterizedTest
    @ValueSource(strings = {
            "/games/elden-ring/wiki/new?title=Foo+Bar",
            "/games/a1/wiki/new?title=",
            "/games/x-y/wiki/new?title=a%29b"})
    void olusturmaFormuLinki_wikiMissingSinifiAlir(String href) {
        String out = renderer.render("[Foo](" + href + ")");

        assertThat(out).contains("class=\"wiki-missing\"").contains("href=\""
                + href.replace("=", "&#61;").replace("+", "&#43;") + "\"");
        assertThat(out).contains("rel=\"nofollow noopener ugc\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/games/elden-ring/wiki/foo",
            "/games/elden-ring/wiki/new",
            "/games/elden-ring/wiki/newer?title=a",
            "/games/Elden-Ring/wiki/new?title=a",
            "/games//wiki/new?title=a",
            "/games/a/b/wiki/new?title=a",
            "/games/a/wiki/new/x?title=a",
            "/x/games/a/wiki/new?title=a",
            "//evil.example/games/a/wiki/new?title=a",
            "https://evil.example/games/a/wiki/new?title=a",
            "http://evil.example/games/a/wiki/new?title=a",
            "/games/a/wiki/new?x=1&title=a"})
    void kalibaUymayanHref_sinifAlmaz(String href) {
        String out = renderer.render("[Foo](" + href + ")");

        assertThat(out).contains("<a ").doesNotContain("class=");
    }

    @Test
    void hamHtmlIleSinifEnjeksiyonu_etiketUretilmez() {
        String out = renderer.render("<a class=\"evil\" href=\"/games/a/wiki/new?title=x\">x</a>");

        assertThat(out).doesNotContain("<a ").doesNotContain("class=\"evil\"");
    }

    @Test
    void hamHtmlWikiMissing_etiketUretilmez() {
        String out = renderer.render("<a class=\"wiki-missing\" href=\"/foo\">x</a>");

        assertThat(out).doesNotContain("<a ");
    }

    @Test
    void javascriptLinki_halaAtilir_sinifVerilmez() {
        String out = renderer.render("[x](javascript:alert(1))");

        assertThat(out).doesNotContain("javascript").doesNotContain("class=");
    }

    @Test
    void sayfaIciKarisikLinkler_yalnizEksikOlanSinifAlir() {
        String out = renderer.render("[a](/games/g/wiki/a) and [b](/games/g/wiki/new?title=b)");

        assertThat(out.split("wiki-missing", -1)).hasSize(2);
        assertThat(out).contains("<a href=\"/games/g/wiki/a\" rel=\"nofollow noopener ugc\">a</a>");
    }

    @Test
    void sinifAttribute_birdenFazlaOlmaz() {
        String out = renderer.render("[b](/games/g/wiki/new?title=b)");

        assertThat(out.split("class=", -1)).hasSize(2);
    }
}
