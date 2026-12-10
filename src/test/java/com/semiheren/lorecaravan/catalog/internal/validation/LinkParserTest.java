package com.semiheren.lorecaravan.catalog.internal.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.semiheren.lorecaravan.catalog.internal.dto.GameRequestForm;

class LinkParserTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    void gecerliHttpVeHttpsLinkleri_satirSatirOkunur() {
        assertThat(LinkParser.parseOrNull("http://a.com\n https://b.com/x?y=1 \r\nHTTPS://C.com"))
                .containsExactly("http://a.com", "https://b.com/x?y=1", "HTTPS://C.com");
    }

    @Test
    void tamBesLink_kabulEdilir() {
        assertThat(LinkParser.parseOrNull("https://1.com\nhttps://2.com\nhttps://3.com\nhttps://4.com\nhttps://5.com"))
                .hasSize(LinkParser.MAX_LINKS);
    }

    @Test
    void altinciLink_reddedilir() {
        assertThat(LinkParser.parseOrNull(
                "https://1.com\nhttps://2.com\nhttps://3.com\nhttps://4.com\nhttps://5.com\nhttps://6.com")).isNull();
    }

    @Test
    void bosSatirlar_sayilmazVeAtlanir() {
        assertThat(LinkParser.parseOrNull("\n\nhttps://1.com\n\n   \nhttps://2.com\n\n")).containsExactly(
                "https://1.com", "https://2.com");
    }

    @Test
    void besLinkSonrasiBosSatirlar_sorunDegil() {
        assertThat(LinkParser.parseOrNull(
                "https://1.com\nhttps://2.com\nhttps://3.com\nhttps://4.com\nhttps://5.com\n\n\n")).hasSize(5);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\n\n", " \r\n \t "})
    void bosGirdi_bosListeVerir(String raw) {
        assertThat(LinkParser.parseOrNull(raw)).isNotNull().isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", "JaVaScRiPt:alert(1)", "ftp://example.com/file", "file:///etc/passwd",
            "data:text/html,<script>alert(1)</script>", "mailto:a@b.com", "example.com", "//example.com",
            "http://", "http:///path", "http://exa mple.com", "https://ok.com\njavascript:alert(1)"})
    void httpOlmayanVeyaBozukLinkler_reddedilir(String raw) {
        assertThat(LinkParser.parseOrNull(raw)).isNull();
    }

    @Test
    void besyuzKarakterdenUzunLink_reddedilir() {
        String longUrl = "https://example.com/" + "a".repeat(481);
        assertThat(longUrl.length()).isGreaterThan(500);
        assertThat(LinkParser.parseOrNull(longUrl)).isNull();
    }

    @Test
    void tamBesyuzKarakterlikLink_kabulEdilir() {
        String url = "https://example.com/" + "a".repeat(480);
        assertThat(url).hasSize(500);
        assertThat(LinkParser.parseOrNull(url)).containsExactly(url);
    }

    @Test
    void validLinksKurali_formUzerindeCalisir() {
        assertThat(violations("https://a.com")).isEmpty();
        assertThat(violations("")).isEmpty();
        assertThat(violations(null)).isEmpty();
        assertThat(violations("javascript:alert(1)")).hasSize(1);
        assertThat(violations("ftp://a.com")).hasSize(1);
        assertThat(violations("https://1.com\nhttps://2.com\nhttps://3.com\nhttps://4.com\nhttps://5.com\nhttps://6.com"))
                .hasSize(1);
    }

    private static Set<ConstraintViolation<GameRequestForm>> violations(String links) {
        return validator.validate(new GameRequestForm("Some Game", links, null));
    }
}
