package com.semiheren.lorecaravan.account.internal.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;

import com.semiheren.lorecaravan.shared.config.AppProperties;
import com.semiheren.lorecaravan.shared.mail.LoreMailProperties;
import com.semiheren.lorecaravan.shared.mail.MailService;

/** Uses the real Thymeleaf engine and message bundle: checks the links mailed to users. */
class AccountMailListenerTest {

    private static final String BASE_URL = "https://lore.test";

    private final MailService mailService = spy(new MailService(mock(JavaMailSender.class),
            com.semiheren.lorecaravan.shared.mail.MailServiceTestSupport.engine(),
            new LoreMailProperties("from@example.test"), new MockEnvironment()));
    private final AccountMailListener listener;

    AccountMailListenerTest() {
        doNothing().when(mailService).send(any(), any(), any(), any());
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("i18n/messages");
        messages.setDefaultEncoding("UTF-8");
        listener = new AccountMailListener(mailService, messages, new AppProperties(BASE_URL));
    }

    @Test
    void dogrulamaPostasi_linkBaseUrlArtiVerifyEmailTokenBicimindedir() {
        listener.on(new UserRegistered("a@example.test", "semih", "tok123"));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("a@example.test"), any(), text.capture(), html.capture());
        assertThat(text.getValue()).contains(BASE_URL + "/verify-email?token=tok123");
        assertThat(html.getValue()).contains("href=\"" + BASE_URL + "/verify-email?token=tok123\"");
    }

    @Test
    void sifirlamaPostasi_linkBaseUrlArtiResetPasswordTokenBicimindedir() {
        listener.on(new PasswordResetRequested("a@example.test", "semih", "rst456"));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("a@example.test"), any(), text.capture(), html.capture());
        assertThat(text.getValue()).contains(BASE_URL + "/reset-password?token=rst456");
        assertThat(html.getValue()).contains("href=\"" + BASE_URL + "/reset-password?token=rst456\"");
    }

    @Test
    void kayitDenemesiPostasi_forgotPasswordLinkiVeDogrulanmamissaResendLinkiIcerir() {
        listener.on(new RegistrationAttemptedWithExistingEmail("a@example.test", "semih", false));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("a@example.test"), any(), text.capture(), html.capture());
        assertThat(text.getValue()).contains(BASE_URL + "/forgot-password").contains(BASE_URL + "/resend-verification")
                .contains("you do not need to do anything");
        assertThat(html.getValue()).contains("href=\"" + BASE_URL + "/forgot-password\"")
                .contains("href=\"" + BASE_URL + "/resend-verification\"");
    }

    @Test
    void kayitDenemesiPostasi_dogrulanmisHesapta_resendLinkiYoktur() {
        listener.on(new RegistrationAttemptedWithExistingEmail("a@example.test", "semih", true));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("a@example.test"), any(), text.capture(), html.capture());
        assertThat(text.getValue()).contains("/forgot-password").doesNotContain("/resend-verification");
        assertThat(html.getValue()).doesNotContain("/resend-verification");
    }
}
