package com.semiheren.lorecaravan.wiki.internal.markup;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.semiheren.lorecaravan.shared.markdown.MarkdownRenderer;

class WikiMarkupTest {

    private final WikiMarkup markup = new WikiMarkup();
    private final MarkdownRenderer renderer = new MarkdownRenderer();

    private static final Function<Collection<String>, Set<String>> NONE = slugs -> Set.of();

    private String md(String source, String... existing) {
        return markup.transform("g", source, slugs -> Set.of(existing)).markdown();
    }

    private String html(String source, String... existing) {
        return renderer.render(md(source, existing));
    }

    // ---- links

    @Test
    void varOlanSayfaLinki_sayfaAdresineGider() {
        assertThat(md("See [[Foo]] now", "foo")).isEqualTo("See [Foo](/games/g/wiki/foo) now");
    }

    @Test
    void etiketliLink_metniEtiketOlur() {
        assertThat(md("[[Foo|the foo page]]", "foo")).isEqualTo("[the foo page](/games/g/wiki/foo)");
    }

    @Test
    void olmayanSayfa_olusturmaFormunaGider() {
        assertThat(md("[[New Page]]")).isEqualTo("[New Page](/games/g/wiki/new?title=New+Page)");
    }

    @Test
    void baslikBosluklari_toplanirVeSlugTekil() {
        assertThat(md("[[  Foo   Bar  ]]", "foo-bar")).isEqualTo("[Foo Bar](/games/g/wiki/foo-bar)");
    }

    @Test
    void sayfaSorgusu_tekilSluglarlaVeTekSeferCagrilir() {
        AtomicInteger calls = new AtomicInteger();
        List<Collection<String>> asked = new ArrayList<>();
        markup.transform("g", "[[Foo]] [[foo|again]] [[Bar Baz]]", slugs -> {
            calls.incrementAndGet();
            asked.add(slugs);
            return Set.of();
        });

        assertThat(calls).hasValue(1);
        assertThat(asked.get(0)).containsExactlyInAnyOrder("foo", "bar-baz");
    }

    @Test
    void linkYoksa_sayfaSorgusuYapilmaz() {
        AtomicInteger calls = new AtomicInteger();

        markup.transform("g", "plain [[Category:X]] text", slugs -> {
            calls.incrementAndGet();
            return Set.of();
        });

        assertThat(calls).hasValue(0);
    }

    @Test
    void nullKaynak_bosSonucVerir() {
        WikiMarkup.Result result = markup.transform("g", null, NONE);

        assertThat(result.markdown()).isEmpty();
        assertThat(result.categories()).isEmpty();
    }

    @Test
    void crlfSatirSonlari_lfOlur() {
        assertThat(md("a\r\nb\rc")).isEqualTo("a\nb\nc");
    }

    // ---- categories

    @Test
    void kategori_metinden_cikarilirVeDondurulur() {
        WikiMarkup.Result result = markup.transform("g", "Text [[Category:Heroes of Old]] end", NONE);

        assertThat(result.markdown()).isEqualTo("Text  end");
        assertThat(result.categories()).containsExactly(new WikiMarkup.Category("heroes-of-old", "Heroes of Old"));
    }

    @Test
    void ayniKategori_birKezGelir_ilkAdKorunur() {
        List<WikiMarkup.Category> categories = markup.categories("[[Category:Heroes]] [[category : HEROES]] [[Category:Zones]]");

        assertThat(categories).extracting(WikiMarkup.Category::slug).containsExactly("heroes", "zones");
        assertThat(categories.get(0).name()).isEqualTo("Heroes");
    }

    @Test
    void bosKategori_duzMetinKalir() {
        WikiMarkup.Result result = markup.transform("g", "[[Category:]]", NONE);

        assertThat(result.categories()).isEmpty();
        assertThat(result.markdown()).isEqualTo("\\[\\[Category\\:\\]\\]");
    }

    @Test
    void kategoriAdiSinirda_kabulSinirAsildaDuzMetin() {
        assertThat(markup.categories("[[Category:" + "a".repeat(80) + "]]")).hasSize(1);
        assertThat(markup.categories("[[Category:" + "a".repeat(81) + "]]")).isEmpty();
    }

    // ---- code is left alone

    @Test
    void citliKodBloguIci_donusmez() {
        String source = "```\n[[Foo]] [[Category:X]]\n```\n[[Foo]]";

        WikiMarkup.Result result = markup.transform("g", source, slugs -> Set.of("foo"));

        assertThat(result.markdown()).isEqualTo("```\n[[Foo]] [[Category:X]]\n```\n[Foo](/games/g/wiki/foo)");
        assertThat(result.categories()).isEmpty();
    }

    @Test
    void tildeCitiVeUzunCit_desteklenir() {
        assertThat(md("~~~\n[[Foo]]\n~~~")).isEqualTo("~~~\n[[Foo]]\n~~~");
        assertThat(md("````\n[[Foo]]\n```\n[[Foo]]\n````")).isEqualTo("````\n[[Foo]]\n```\n[[Foo]]\n````");
    }

    @Test
    void kapanmayanCit_sonaKadarKodSayilir() {
        assertThat(md("```\n[[Foo]]\n[[Bar]]")).isEqualTo("```\n[[Foo]]\n[[Bar]]");
    }

    @Test
    void satirIciKod_donusmezAmaDisindakiDonusur() {
        assertThat(md("`[[Foo]]` and [[Foo]] and ``[[Foo]]``", "foo"))
                .isEqualTo("`[[Foo]]` and [Foo](/games/g/wiki/foo) and ``[[Foo]]``");
    }

    @Test
    void kapanmayanBacktick_kodSayilmaz() {
        assertThat(md("` [[Foo]]", "foo")).isEqualTo("` [Foo](/games/g/wiki/foo)");
    }

    // ---- malformed / hostile

    @Test
    void bosVeBoslukluBaslik_duzMetinKalir() {
        assertThat(md("[[]]")).isEqualTo("[[]]");
        assertThat(md("[[   ]]")).isEqualTo("\\[\\[   \\]\\]");
    }

    @Test
    void yalnizcaSembolBaslik_duzMetinKalir() {
        assertThat(md("[[???]]")).isEqualTo("\\[\\[\\?\\?\\?\\]\\]");
    }

    @Test
    void baslikSiniri_160KarakterLinkOlur161DuzMetin() {
        assertThat(md("[[" + "a".repeat(160) + "]]")).startsWith("[" + "a".repeat(160) + "](/games/g/wiki/");
        assertThat(md("[[" + "a".repeat(161) + "]]")).doesNotContain("](/games/");
    }

    @Test
    void cokUzunIc_400UstuEslesmez() {
        String source = "[[" + "a".repeat(401) + "]]";

        assertThat(md(source)).isEqualTo(source);
    }

    @Test
    void kapanmayanKoseliParantez_degismez() {
        assertThat(md("[[Foo")).isEqualTo("[[Foo");
        assertThat(md("Foo]]")).isEqualTo("Foo]]");
        assertThat(md("[[Foo]")).isEqualTo("[[Foo]");
    }

    @Test
    void icIceParantez_icteki_linkOlurDisKalir() {
        String out = md("[[a [[b]] c]]", "b");

        assertThat(out).isEqualTo("[[a [b](/games/g/wiki/b) c]]");
    }

    @Test
    void satirAtlayanLink_eslesmez() {
        assertThat(md("[[Foo\nBar]]")).isEqualTo("[[Foo\nBar]]");
    }

    @Test
    void markdownOzelKarakterleri_etiketteKacirilir() {
        String out = md("[[a]b]] [[x*y*z|*bold* (p) \\]]", "x-y-z");

        assertThat(out).isEqualTo("[[a]b]] [\\*bold\\* \\(p\\) \\\\](/games/g/wiki/x-y-z)");
    }

    @Test
    void baslikOzelKarakterleri_urlde_yuzdeKodlanir() {
        String out = md("[[a)b(c*d]]");

        assertThat(out).isEqualTo("[a\\)b\\(c\\*d](/games/g/wiki/new?title=a%29b%28c*d)");
    }

    @Test
    void scriptBasligi_htmlUretmez() {
        String out = html("[[<script>alert(1)</script>]]");

        assertThat(out).doesNotContain("<script").doesNotContain("</script");
        assertThat(out).contains("wiki-missing");
    }

    @Test
    void scriptEtiketi_htmlUretmez() {
        String out = html("[[Foo|<img src=x onerror=alert(1)>]]", "foo");

        assertThat(out).doesNotContain("<img").doesNotContain("<script");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[[x|y](javascript:alert(1))]]",
            "[[x|y](javascript:alert(1))",
            "[[Foo|a](javascript:alert(1)) b]]",
            "[[x]](javascript:alert(1))",
            "[[x|](JaVaScRiPt:alert(1))]]"})
    void javascriptEnjeksiyonu_calisanLinkUretmez(String source) {
        String out = html(source, "x", "foo");

        assertThat(out.toLowerCase()).doesNotContain("href=\"javascript");
    }

    @Test
    void etiketteKapatmaDenemesi_urlKacirmaOlmaz() {
        assertThat(html("[[Foo|a\\](javascript:alert(1))]]", "foo").toLowerCase()).doesNotContain("href=\"javascript");
    }

    // ---- limit of different link targets

    @Test
    void altiYuzFarkliHedef_sorguyaEnFazla500Girer_fazlasiBaglantisizDuzMetin() {
        StringBuilder source = new StringBuilder();
        for (int i = 1; i <= 600; i++) {
            source.append("[[Target ").append(i).append("]] ");
        }
        List<Collection<String>> asked = new ArrayList<>();

        String out = markup.transform("g", source.toString(), slugs -> {
            asked.add(List.copyOf(slugs));
            return Set.of();
        }).markdown();

        assertThat(asked).hasSize(1);
        assertThat(asked.get(0)).hasSize(WikiMarkup.MAX_LINK_TARGETS).doesNotContain("target-501");
        assertThat(out).contains("/games/g/wiki/new?title=Target+500").doesNotContain("title=Target+501")
                .doesNotContain("title=Target+600");
        // beyond the limit the text stays, with no link
        assertThat(out).contains("\\[\\[Target 501\\]\\]").contains("\\[\\[Target 600\\]\\]");
    }

    @Test
    void ayniHedefinTekrari_sinirdan_sayilmaz() {
        StringBuilder source = new StringBuilder();
        for (int i = 1; i <= 500; i++) {
            source.append("[[T").append(i).append("]] ");
        }
        source.append("[[T1]] [[T500|again]]");

        String out = markup.transform("g", source.toString(), slugs -> Set.of("t1")).markdown();

        assertThat(out).contains("[again](/games/g/wiki/new?title=T500)").doesNotContain("\\[\\[");
    }
}
