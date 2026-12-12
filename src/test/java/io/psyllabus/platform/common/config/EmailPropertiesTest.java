package io.psyllabus.platform.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmailPropertiesTest {

    private EmailProperties bind(Map<String, String> props) {
        return new Binder(new MapConfigurationPropertySource(props))
                .bind("app.email", EmailProperties.class).orElseGet(EmailProperties::new);
    }

    @Test
    void resendSelected_withNoMailtrapSettings_startsFine() {
        // Mirrors prod: only RESEND_API_KEY is set; MAILTRAP_PROD_* resolve to empty defaults.
        EmailProperties props = bind(Map.of(
                "app.email.provider", "resend",
                "app.email.resend.host", "smtp.resend.com",
                "app.email.resend.port", "587",
                "app.email.resend.username", "resend",
                "app.email.resend.password", "re_live_key",
                "app.email.mailtrap.host", "live.smtp.mailtrap.io",
                "app.email.mailtrap.port", "587",
                "app.email.mailtrap.username", "",
                "app.email.mailtrap.password", ""));

        assertThatCode(props::validateActive).doesNotThrowAnyException();
        assertThat(props.getActiveSmtp().host()).isEqualTo("smtp.resend.com");
    }

    @Test
    void activeProviderMissingCredentials_failsFastWithClearMessage() {
        EmailProperties props = bind(Map.of(
                "app.email.provider", "mailtrap",
                "app.email.mailtrap.host", "live.smtp.mailtrap.io",
                "app.email.mailtrap.port", "587",
                "app.email.mailtrap.username", "",
                "app.email.mailtrap.password", ""));

        assertThatThrownBy(props::validateActive)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mailtrap")
                .hasMessageContaining("username")
                .hasMessageContaining("password");
    }

    @Test
    void unknownProvider_isRejected() {
        EmailProperties props = bind(Map.of("app.email.provider", "sendgrid"));
        assertThatThrownBy(props::validateActive).hasMessageContaining("resend' or 'mailtrap");
    }
}
