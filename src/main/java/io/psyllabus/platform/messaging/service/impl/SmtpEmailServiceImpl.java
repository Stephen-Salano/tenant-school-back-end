package io.psyllabus.platform.messaging.service.impl;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.psyllabus.platform.common.config.EmailProperties;
import io.psyllabus.platform.common.exception.MessagingException;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.service.EmailRenderException;
import io.psyllabus.platform.messaging.service.EmailService;
import io.psyllabus.platform.messaging.service.MailRoute;
import io.psyllabus.platform.messaging.service.MailSenderResolver;
import jakarta.annotation.PostConstruct;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
@Slf4j
public class SmtpEmailServiceImpl implements EmailService {

    private final SpringTemplateEngine emailTemplateEngine;
    private final MeterRegistry meterRegistry;
    private final EmailProperties emailProperties;
    private final MailSenderResolver mailSenderResolver;

    private Counter sentCounter;
    private Counter failedCounter;
    private Timer sendTimer;

    @PostConstruct
    void initMetrics() {
        sentCounter = meterRegistry.counter("notifications.email.sent.total");
        failedCounter = meterRegistry.counter("notifications.email.failed.total");
        sendTimer = meterRegistry.timer("notifications.email.duration.seconds");
    }

    @Override
    public void send(EmailMessage message, MailRoute route) {
        log.info("Email send start [to={}, template={}, platformRoute={}]",
                message.to(), message.templateType(), route.platform());

        String html = renderTemplate(message); // EmailRenderException is not retryable
        stagger();

        sendTimer.record(() -> {
            try {
                MimeMessage mimeMessage = route.sender().createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
                helper.setFrom(new InternetAddress(route.fromAddress(), route.fromName(), StandardCharsets.UTF_8.name()));
                if (route.replyTo() != null) {
                    helper.setReplyTo(route.replyTo());
                }
                helper.setTo(message.to());
                helper.setSubject(subjectFor(message));
                helper.setText(html, true);

                route.sender().send(mimeMessage);
                sentCounter.increment();
                log.info("Email delivered [to={}, template={}]", message.to(), message.templateType());
            } catch (Exception ex) {
                failedCounter.increment();
                log.error("Email delivery failed [to={}, template={}, error={}]",
                        message.to(), message.templateType(), ex.getMessage());
                throw new MessagingException("Failed to deliver email via SMTP", ex);
            }
        });
    }

    @Override
    public void sendToSupport(String from, String subject, String body) {
        MailRoute route = mailSenderResolver.platformRoute();
        try {
            String htmlBody = String.format("<p><strong>From:</strong> %s</p><p>%s</p>",
                    escapeHtml(from), escapeHtml(body));
            MimeMessage mimeMessage = route.sender().createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
            helper.setFrom(route.fromAddress());
            helper.setTo(emailProperties.getSupportEmail());
            helper.setReplyTo(from);
            helper.setSubject("Support Request: " + subject);
            helper.setText(htmlBody, true);

            route.sender().send(mimeMessage);
            sentCounter.increment();
            log.info("Support email routed successfully [from={}]", from);
        } catch (Exception ex) {
            failedCounter.increment();
            log.error("Support email routing failed [from={}, error={}]", from, ex.getMessage());
            throw new MessagingException("Failed to deliver support email via SMTP", ex);
        }
    }

    private void stagger() {
        long ms = emailProperties.getStaggerMs();
        if (ms > 0) {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new MessagingException("Interrupted before SMTP send", e);
            }
        }
    }

    private String renderTemplate(EmailMessage message) {
        try {
            Context ctx = new Context();
            ctx.setVariable("toName", message.toName());
            if (message.variables() != null) {
                message.variables().forEach(ctx::setVariable);
            }
            return emailTemplateEngine.process(message.templateType().templateName, ctx);
        } catch (RuntimeException ex) {
            throw new EmailRenderException("Failed to render template " + message.templateType(), ex);
        }
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String subjectFor(EmailMessage message) {
        return switch (message.templateType()) {
            case PASSWORD_RESET -> "Reset your Psyllabus password";
            case IMPORT_COMPLETE_SUMMARY -> "Bulk import completed — Psyllabus";
            case IMPORT_FAILED -> "Bulk import failed — action required";
            case SYSTEM_NOTIFICATION -> "New notification from Psyllabus";
            case WELCOME_ADMIN -> "Welcome to Psyllabus — Set Your Password";
            case WELCOME_ADMIN_CONFIRMATION -> "Your Psyllabus password has been set";
            case ACCOUNT_WELCOME -> "Your Psyllabus account is ready";
        };
    }
}
