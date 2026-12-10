package com.semiheren.lorecaravan.shared.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;

class MailServiceTest {

    static MailService service(MockEnvironment env) {
        return new MailService(mock(JavaMailSender.class), MailServiceTestSupport.engine(), new LoreMailProperties("from@example.test"),
                env);
    }

    @Test
    void render_kullaniciAdiHtmlEscapeEdilir() {
        MailService service = service(new MockEnvironment());

        for (String template : new String[] {"verify-email", "password-reset"}) {
            String html = service.render(template, Locale.ENGLISH,
                    Map.of("username", "<b>x</b>", "link", "https://lore.test/x?token=abc"));

            assertThat(html).contains("&lt;b&gt;x&lt;/b&gt;").doesNotContain("<b>x</b>");
        }
    }

    @Test
    void render_linkHemAnkrajaHemMetneYazilir() {
        MailService service = service(new MockEnvironment());

        String html = service.render("verify-email", Locale.ENGLISH,
                Map.of("username", "semih", "link", "https://lore.test/verify-email?token=abc"));

        assertThat(html).contains("href=\"https://lore.test/verify-email?token=abc\"")
                .contains(">https://lore.test/verify-email?token=abc<");
    }

    @Test
    void render_kayitDenemesiSablonu_linklerDogruVeKullaniciAdiEscapeEdilir() {
        MailService service = service(new MockEnvironment());
        Map<String, Object> vars = Map.of("username", "<b>x</b>", "forgotUrl", "https://lore.test/forgot-password",
                "resendUrl", "https://lore.test/resend-verification", "unverified", true);

        String html = service.render("registration-attempt", Locale.ENGLISH, vars);

        assertThat(html).contains("&lt;b&gt;x&lt;/b&gt;").doesNotContain("<b>x</b>")
                .contains("href=\"https://lore.test/forgot-password\"")
                .contains("href=\"https://lore.test/resend-verification\"");
        String verified = service.render("registration-attempt", Locale.ENGLISH,
                Map.of("username", "x", "forgotUrl", "https://lore.test/forgot-password",
                        "resendUrl", "https://lore.test/resend-verification", "unverified", false));
        assertThat(verified).contains("/forgot-password").doesNotContain("/resend-verification");
    }

    @Test
    void prodProfilindeBosMailHost_acilistaHataVerir() {
        MockEnvironment env = new MockEnvironment().withProperty("spring.mail.host", "");
        env.setActiveProfiles("prod");

        assertThatThrownBy(() -> service(env)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAIL_HOST");
    }

    @Test
    void prodProfilindeDoluMailHostVeProfilsizBosHost_kabulEdilir() {
        MockEnvironment prod = new MockEnvironment().withProperty("spring.mail.host", "smtp.example.test");
        prod.setActiveProfiles("prod");

        assertThatCode(() -> service(prod)).doesNotThrowAnyException();
        assertThatCode(() -> service(new MockEnvironment())).doesNotThrowAnyException();
    }
}
