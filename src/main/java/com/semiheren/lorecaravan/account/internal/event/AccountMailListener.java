package com.semiheren.lorecaravan.account.internal.event;

import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.UriComponentsBuilder;

import com.semiheren.lorecaravan.shared.config.AppProperties;
import com.semiheren.lorecaravan.shared.mail.MailService;

/** Sends account e-mails after the originating transaction committed, off the request thread. */
@Component
public class AccountMailListener {

    private static final Logger log = LoggerFactory.getLogger(AccountMailListener.class);
    private static final Locale LOCALE = Locale.ENGLISH;

    private final MailService mailService;
    private final MessageSource messages;
    private final AppProperties appProperties;

    public AccountMailListener(MailService mailService, MessageSource messages, AppProperties appProperties) {
        this.mailService = mailService;
        this.messages = messages;
        this.appProperties = appProperties;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(UserRegistered event) {
        sendVerification(event.email(), event.username(), event.verificationToken());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(VerificationResent event) {
        sendVerification(event.email(), event.username(), event.verificationToken());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(PasswordResetRequested event) {
        send(event.email(), event.username(), "password-reset", "mail.reset", "/reset-password", event.resetToken());
    }

    /** Also fires without a transaction: the sign-up attempt path does not write anything. */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(RegistrationAttemptedWithExistingEmail event) {
        try {
            String forgotUrl = url("/forgot-password");
            String resendUrl = url("/resend-verification");
            boolean unverified = !event.emailVerified();
            String subject = messages.getMessage("mail.attempt.subject", null, LOCALE);
            String text = messages.getMessage("mail.attempt.text", new Object[] {event.username(), forgotUrl}, LOCALE)
                    + (unverified ? messages.getMessage("mail.attempt.text.unverified",
                            new Object[] {resendUrl}, LOCALE) : "");
            String html = mailService.render("registration-attempt", LOCALE, Map.of("username", event.username(),
                    "forgotUrl", forgotUrl, "resendUrl", resendUrl, "unverified", unverified));
            mailService.send(event.email(), subject, text, html);
        } catch (RuntimeException e) {
            log.error("Could not send 'registration-attempt' mail", e);
        }
    }

    private String url(String path) {
        return UriComponentsBuilder.fromUriString(appProperties.baseUrl()).path(path).build().toUriString();
    }

    private void sendVerification(String email, String username, String token) {
        send(email, username, "verify-email", "mail.verify", "/verify-email", token);
    }

    private void send(String to, String username, String template, String keyPrefix, String path, String token) {
        try {
            String link = UriComponentsBuilder.fromUriString(appProperties.baseUrl())
                    .path(path).queryParam("token", token).build().toUriString();
            String subject = messages.getMessage(keyPrefix + ".subject", null, LOCALE);
            String text = messages.getMessage(keyPrefix + ".text", new Object[] {username, link}, LOCALE);
            String html = mailService.render(template, LOCALE, Map.of("username", username, "link", link));
            mailService.send(to, subject, text, html);
        } catch (RuntimeException e) {
            log.error("Could not send '{}' mail", template, e);
        }
    }
}
