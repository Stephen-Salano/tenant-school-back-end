package io.psyllabus.platform.messaging.service;

import io.psyllabus.platform.common.config.EmailProperties;
import io.psyllabus.platform.common.config.SmtpMailConfiguration;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.enums.EmailTemplateType;
import io.psyllabus.platform.tenant.secret.dto.response.ChannelConfigResponse;
import io.psyllabus.platform.tenant.secret.enums.SecretType;
import io.psyllabus.platform.tenant.secret.service.TenantChannelConfigService;
import io.psyllabus.platform.tenant.secret.service.TenantSecretService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Decides which SMTP account an email is sent through.
 *
 * <ul>
 *   <li><b>Platform route</b> — platform-owned templates (school admin welcome and its
 *       confirmation) always use the platform account and ignore the school's
 *       email-enabled switch.</li>
 *   <li><b>Tenant route</b> — everything else needs the school's email channel enabled
 *       <em>and</em> the school's own Resend API key ({@link SecretType#RESEND_API_KEY}),
 *       used as the password for {@code smtp.resend.com}. Without a key the email is
 *       skipped; schools never fall back to the shared platform account.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MailSenderResolver {

    static final Set<EmailTemplateType> PLATFORM_TEMPLATES = Set.of(
            EmailTemplateType.WELCOME_ADMIN,
            EmailTemplateType.WELCOME_ADMIN_CONFIRMATION
    );

    private static final String RESEND_SMTP_HOST = "smtp.resend.com";
    private static final int RESEND_SMTP_PORT = 587;
    private static final String RESEND_SMTP_USERNAME = "resend";

    private final JavaMailSender platformMailSender;
    private final EmailProperties emailProperties;
    private final TenantChannelConfigService channelConfigService;
    private final TenantSecretService tenantSecretService;

    /** The route for {@code message}, or empty when the email must be skipped. */
    public Optional<MailRoute> resolve(EmailMessage message) {
        if (PLATFORM_TEMPLATES.contains(message.templateType())) {
            return Optional.of(platformRoute());
        }

        UUID tenantId = message.tenantId();
        if (!channelConfigService.isEmailEnabled(tenantId)) {
            log.debug("Email disabled for tenant={} — skipping [template={}]", tenantId, message.templateType());
            return Optional.empty();
        }

        Optional<String> apiKey = tenantSecretService.getRawValue(tenantId, SecretType.RESEND_API_KEY);
        if (apiKey.isEmpty() || apiKey.get().isBlank()) {
            log.warn("No Resend key configured for tenant={} — skipping [template={}]", tenantId, message.templateType());
            return Optional.empty();
        }

        // Built per send: construction opens no connection, and a rotated key takes effect immediately.
        JavaMailSender tenantSender = SmtpMailConfiguration.buildSender(
                RESEND_SMTP_HOST, RESEND_SMTP_PORT, RESEND_SMTP_USERNAME, apiKey.get());

        ChannelConfigResponse config = channelConfigService.getConfig(tenantId);
        String fromName = isBlank(config.emailFromName()) ? emailProperties.getFromName() : config.emailFromName();
        String replyTo = isBlank(config.emailReplyTo()) ? null : config.emailReplyTo();

        return Optional.of(new MailRoute(tenantSender, emailProperties.getFrom(), fromName, replyTo, false));
    }

    /** True when a tenant-route email for this school would actually be sent. */
    public boolean canSendTenantEmail(UUID tenantId) {
        return channelConfigService.isEmailEnabled(tenantId)
                && tenantSecretService.getRawValue(tenantId, SecretType.RESEND_API_KEY)
                        .filter(k -> !k.isBlank())
                        .isPresent();
    }

    public MailRoute platformRoute() {
        return new MailRoute(platformMailSender, emailProperties.getFrom(), emailProperties.getFromName(), null, true);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
