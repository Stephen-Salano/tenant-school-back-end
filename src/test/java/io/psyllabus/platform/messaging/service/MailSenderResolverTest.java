package io.psyllabus.platform.messaging.service;

import io.psyllabus.platform.auth.enums.UserType;
import io.psyllabus.platform.common.config.EmailProperties;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.enums.EmailTemplateType;
import io.psyllabus.platform.tenant.secret.dto.response.ChannelConfigResponse;
import io.psyllabus.platform.tenant.secret.enums.SecretType;
import io.psyllabus.platform.tenant.secret.service.TenantChannelConfigService;
import io.psyllabus.platform.tenant.secret.service.TenantSecretService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class MailSenderResolverTest {

    private final UUID tenantId = UUID.randomUUID();
    private JavaMailSender platformSender;
    private TenantChannelConfigService channelConfig;
    private TenantSecretService secrets;
    private MailSenderResolver resolver;

    @BeforeEach
    void setUp() {
        platformSender = mock(JavaMailSender.class);
        channelConfig = mock(TenantChannelConfigService.class);
        secrets = mock(TenantSecretService.class);
        resolver = new MailSenderResolver(platformSender, new EmailProperties(), channelConfig, secrets);
    }

    private EmailMessage msg(EmailTemplateType type) {
        return new EmailMessage("k", tenantId, "a@b.co", "A", UserType.ADMIN, type, Map.of());
    }

    @Test
    void platformTemplates_usePlatformAccount_evenWhenSchoolEmailIsDisabled() {
        when(channelConfig.isEmailEnabled(tenantId)).thenReturn(false);

        Optional<MailRoute> route = resolver.resolve(msg(EmailTemplateType.WELCOME_ADMIN));

        assertThat(route).isPresent();
        assertThat(route.get().platform()).isTrue();
        assertThat(route.get().sender()).isSameAs(platformSender);
        verifyNoInteractions(secrets);
    }

    @Test
    void tenantTemplate_withoutSchoolKey_isSkipped_notSentViaPlatform() {
        when(channelConfig.isEmailEnabled(tenantId)).thenReturn(true);
        when(secrets.getRawValue(tenantId, SecretType.RESEND_API_KEY)).thenReturn(Optional.empty());

        assertThat(resolver.resolve(msg(EmailTemplateType.ACCOUNT_WELCOME))).isEmpty();
    }

    @Test
    void tenantTemplate_whenSchoolEmailDisabled_isSkipped() {
        when(channelConfig.isEmailEnabled(tenantId)).thenReturn(false);

        assertThat(resolver.resolve(msg(EmailTemplateType.ACCOUNT_WELCOME))).isEmpty();
    }

    @Test
    void tenantTemplate_withSchoolKey_usesSchoolAccountAndChannelSettings() {
        when(channelConfig.isEmailEnabled(tenantId)).thenReturn(true);
        when(secrets.getRawValue(tenantId, SecretType.RESEND_API_KEY)).thenReturn(Optional.of("re_school"));
        when(channelConfig.getConfig(tenantId)).thenReturn(new ChannelConfigResponse(
                tenantId, true, false, "St Mary's", "office@stmary.ac.ke", true, false, null));

        MailRoute route = resolver.resolve(msg(EmailTemplateType.ACCOUNT_WELCOME)).orElseThrow();

        assertThat(route.platform()).isFalse();
        assertThat(route.sender()).isNotSameAs(platformSender);
        assertThat(route.fromName()).isEqualTo("St Mary's");
        assertThat(route.replyTo()).isEqualTo("office@stmary.ac.ke");
    }
}
