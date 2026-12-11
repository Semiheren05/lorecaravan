package com.semiheren.lorecaravan.build.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

import com.semiheren.lorecaravan.shared.error.NotFoundException;

class ContentPathsTest {

    @Test
    void idVeSlug_ayrilir() {
        ContentPaths.IdSlug path = ContentPaths.parse("123-fire-mage");

        assertThat(path.id()).isEqualTo(123L);
        assertThat(path.slug()).isEqualTo("fire-mage");
    }

    @Test
    void sadeceId_slugNullOlur() {
        ContentPaths.IdSlug path = ContentPaths.parse("42");

        assertThat(path.id()).isEqualTo(42L);
        assertThat(path.slug()).isNull();
    }

    @Test
    void tireSonrasiBos_slugBosStringOlur() {
        assertThat(ContentPaths.parse("7-").slug()).isEmpty();
    }

    @Test
    void basindakiSifirlar_idyiEtkilemez() {
        assertThat(ContentPaths.parseId("0012-x")).isEqualTo(12L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "-1", "-1-x", "", " ", "12a-x", "x-12", "1.5", "9999999999999999999-x", "1 2"})
    void gecersizYol_notFoundFirlatir(String raw) {
        assertThatThrownBy(() -> ContentPaths.parse(raw)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void nullYol_notFoundFirlatir() {
        assertThatThrownBy(() -> ContentPaths.parse(null)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void enBuyukOnSekizHaneliId_kabulEdilir() {
        assertThat(ContentPaths.parseId("999999999999999999-x")).isEqualTo(999_999_999_999_999_999L);
    }

    @Test
    void kalicYonlendirme_301Ile() {
        ModelAndView mav = ContentPaths.permanentRedirect("/games/g/builds/1-x");

        assertThat(mav.getView()).isInstanceOf(RedirectView.class);
        RedirectView view = (RedirectView) mav.getView();
        assertThat(view.getUrl()).isEqualTo("/games/g/builds/1-x");
        assertThat(mav.getStatus()).isNull();
        assertThat(org.springframework.test.util.ReflectionTestUtils.getField(view, "statusCode"))
                .isEqualTo(HttpStatus.MOVED_PERMANENTLY);
    }
}
