package com.semiheren.lorecaravan.shared.markdown;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MarkdownRendererTest {

    private final MarkdownRenderer renderer = new MarkdownRenderer();

    private String html(String markdown) {
        return renderer.render(markdown);
    }

    // ---- null / empty / length

    @Test
    void nullGirdi_bosStringDoner() {
        assertThat(renderer.render(null)).isEmpty();
    }

    @Test
    void bosVeBosluktanOlusanGirdi_bosStringDoner() {
        assertThat(renderer.render("")).isEmpty();
        assertThat(renderer.render("   \n\t ")).isEmpty();
    }

    @Test
    void uzunlukSiniriniAsanGirdi_kesilir() {
        String out = renderer.render("abcdefghij", 5);

        assertThat(out).contains("abcde").doesNotContain("abcdef");
    }

    @Test
    void uzunlukSiniriTamOlarak_kesmez() {
        assertThat(renderer.render("abcde", 5)).contains("abcde");
    }

    @Test
    void sifirUzunluk_bosDoner() {
        assertThat(renderer.render("abc", 0)).isEmpty();
    }

    @Test
    void varsayilanSinirdanUzunGirdi_kesilirVeHataVermez() {
        String out = html("a".repeat(MarkdownRenderer.DEFAULT_MAX_LENGTH + 500));

        assertThat(out.length()).isLessThan(MarkdownRenderer.DEFAULT_MAX_LENGTH + 20);
    }

    // ---- XSS

    @Test
    void scriptEtiketi_calistirilamazHaleGelir() {
        String out = html("<script>alert(1)</script>merhaba");

        assertThat(out).doesNotContain("<script");
        assertThat(out).contains("merhaba");
    }

    @Test
    void imgOnerror_etiketUretilmez() {
        String out = html("<img src=x onerror=alert(1)>");

        assertThat(out).doesNotContain("<img").contains("&lt;img");
    }

    @Test
    void markdownResim_gorunmez() {
        String out = html("![alt](https://example.com/a.png)");

        assertThat(out).doesNotContain("<img").doesNotContain("src=");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[x](javascript:alert(1))",
            "[x](JaVaScRiPt:alert(1))",
            "[x](JAVASCRIPT:alert(1))",
            "[x](data:text/html,<script>alert(1)</script>)",
            "[x](vbscript:msgbox(1))",
            "[x](javascript&#58;alert(1))",
            "[x](&#106;avascript:alert(1))",
            "[x](java\tscript:alert(1))",
            "<javascript:alert(1)>",
    })
    void tehlikeliLinkSemalari_hrefOlarakCikmaz(String markdown) {
        String out = html(markdown).toLowerCase();

        assertThat(out).doesNotContain("href=\"javascript").doesNotContain("href=\"data:")
                .doesNotContain("href=\"vbscript");
    }

    @Test
    void autolinkJavascript_linkOlmaz() {
        String out = html("javascript:alert(1)").toLowerCase();

        assertThat(out).doesNotContain("<a ");
    }

    @Test
    void hamHtmlAnchor_etiketOlarakCikmaz() {
        String out = html("<a href=\"javascript:alert(1)\" onclick=\"x()\">tikla</a>");

        assertThat(out).doesNotContain("<a ").doesNotContain("onclick=\"");
    }

    @Test
    void hamHtmlAnchorHttp_yineDeEtiketOlmaz() {
        String out = html("<a href=\"https://example.com\">tikla</a>");

        assertThat(out).doesNotContain("<a ");
    }

    @Test
    void iframeVeStyle_etiketOlarakCikmaz() {
        assertThat(html("<iframe src=\"https://evil.test\"></iframe>")).doesNotContain("<iframe");
        assertThat(html("<style>body{display:none}</style>")).doesNotContain("<style");
    }

    @Test
    void olayAttributeleri_etiketIcindeKalmaz() {
        String out = html("<p onmouseover=\"alert(1)\">x</p><div onclick=alert(1)>y</div><svg onload=alert(1)>");

        assertThat(out).doesNotContain("<svg").doesNotContain("<div").doesNotContain("<p onmouseover");
    }

    @Test
    void entityIleGizlenmisJavascript_hrefOlmaz() {
        String out = html("<a href=\"javascript&#58;alert(1)\">x</a> [y](javascript&#58;alert(1))").toLowerCase();

        assertThat(out).doesNotContain("href=\"javascript");
    }

    // ---- allowed

    @Test
    void baslikSeviyeleri_h1h2ye_h5h6h4e_kayar() {
        String out = html("# a\n\n## b\n\n### c\n\n#### d\n\n##### e\n\n###### f");

        assertThat(out).doesNotContain("<h1").doesNotContain("<h5").doesNotContain("<h6");
        assertThat(out).contains("<h2>a</h2>").contains("<h2>b</h2>").contains("<h3>c</h3>")
                .contains("<h4>d</h4>").contains("<h4>e</h4>").contains("<h4>f</h4>");
    }

    @Test
    void tablo_korunur() {
        String out = html("| a | b |\n|---|---|\n| 1 | 2 |");

        assertThat(out).contains("<table>").contains("<th>a</th>").contains("<td>2</td>");
    }

    @Test
    void kodBlogu_alintiListeVeUstuCizili_korunur() {
        String out = html("```\ncode\n```\n\n> quote\n\n- one\n- two\n\n1. x\n\n~~gone~~");

        assertThat(out).contains("<pre><code>").contains("<blockquote>").contains("<ul>").contains("<li>one</li>")
                .contains("<ol>").contains("<del>gone</del>");
    }

    @Test
    void kodBloguIcindekiHtml_kacirilir() {
        String out = html("```\n<script>alert(1)</script>\n```");

        assertThat(out).doesNotContain("<script").contains("&lt;script&gt;");
    }

    @Test
    void httpHttpsMailtoLinkleri_nofollowRelIleCikar() {
        String out = html("[a](http://example.com) [b](https://example.com/x) [c](mailto:a@example.com)");

        assertThat(out).contains("href=\"http://example.com\"").contains("href=\"https://example.com/x\"")
                .contains("href=\"mailto:a&#64;example.com\"");
        assertThat(out.split("rel=\"nofollow noopener ugc\"", -1)).hasSize(4);
    }

    @Test
    void otomatikLink_relAlir() {
        String out = html("bkz https://example.com/yol");

        assertThat(out).contains("href=\"https://example.com/yol\"").contains("rel=\"nofollow noopener ugc\"");
    }

    @Test
    void relAttributeiGirdidenGelirseEzilir() {
        // ham HTML kacirildigi icin <a> olusmaz; markdown linkinde ise rel her zaman sabittir
        String out = html("[x](https://example.com)");

        assertThat(out).contains("rel=\"nofollow noopener ugc\"").doesNotContain("target=");
    }
}
