package io.psyllabus.platform.common.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Platform SMTP settings under {@code app.email}.
 *
 * <p>Both provider blocks bind with empty defaults, so an unused provider never blocks
 * startup. {@link #validateActive()} checks only the provider that is selected.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.email")
public class EmailProperties {

    private String provider = "mailtrap";
    private long staggerMs = 10000;
    private String from = "noreply@psyllabus.co.ke";
    private String fromName = "Psyllabus";
    private String supportEmail = "support@psyllabus.co.ke";
    private SmtpProvider resend = new SmtpProvider("smtp.resend.com", 587, "resend", "");
    private SmtpProvider mailtrap = new SmtpProvider("sandbox.smtp.mailtrap.io", 2525, "", "");

    public SmtpProvider getActiveSmtp() {
        return switch (provider == null ? "" : provider.trim().toLowerCase()) {
            case "mailtrap" -> mailtrap;
            case "resend" -> resend;
            default -> throw new IllegalStateException(
                    "app.email.provider must be 'resend' or 'mailtrap', got '" + provider + "'");
        };
    }

    /** Fails fast when the selected provider lacks settings; the other provider is ignored. */
    public void validateActive() {
        SmtpProvider smtp = getActiveSmtp();
        List<String> missing = new ArrayList<>();
        if (isBlank(smtp.host())) missing.add("host");
        if (smtp.port() == null || smtp.port() <= 0) missing.add("port");
        if (isBlank(smtp.username())) missing.add("username");
        if (isBlank(smtp.password())) missing.add("password");
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Email provider '" + provider + "' is missing app.email."
                    + provider + "." + String.join(", ", missing)
                    + " (check the matching environment variables)");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public record SmtpProvider(String host, Integer port, String username, String password) {}
}
