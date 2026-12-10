package com.semiheren.lorecaravan.shared.mail;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

/** Sends multipart (text + HTML) e-mails and renders Thymeleaf templates from {@code templates/mail}. */
@Service
@EnableConfigurationProperties(LoreMailProperties.class)
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final LoreMailProperties properties;

    public MailService(JavaMailSender mailSender, TemplateEngine templateEngine, LoreMailProperties properties,
            Environment environment) {
        if (environment.acceptsProfiles(Profiles.of("prod"))
                && !StringUtils.hasText(environment.getProperty("spring.mail.host"))) {
            throw new IllegalStateException("spring.mail.host (MAIL_HOST) must be set in the prod profile");
        }
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.properties = properties;
    }

    /** Sends a multipart message. Throws {@link MailException} when sending fails. */
    public void send(String to, String subject, String textBody, String htmlBody) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(properties.from());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(textBody, htmlBody);
            mailSender.send(message);
            log.info("Mail sent: subject='{}'", subject);
        } catch (MessagingException e) {
            throw new MailPreparationException(e);
        }
    }

    /** Renders {@code templates/mail/<name>.html} with the given variables. */
    public String render(String name, Locale locale, Map<String, Object> variables) {
        Context context = new Context(locale, variables);
        return templateEngine.process("mail/" + name, context);
    }
}
