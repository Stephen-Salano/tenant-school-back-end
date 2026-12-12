package io.psyllabus.platform.auth.services;

import io.psyllabus.platform.audit.service.AuditService;
import io.psyllabus.platform.auth.dto.responses.CredentialHandover;
import io.psyllabus.platform.auth.entities.User;
import io.psyllabus.platform.auth.enums.CredentialDelivery;
import io.psyllabus.platform.auth.enums.UserType;
import io.psyllabus.platform.auth.repository.UserRepository;
import io.psyllabus.platform.common.exception.ValidationException;
import io.psyllabus.platform.common.util.TenantContext;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.enums.EmailTemplateType;
import io.psyllabus.platform.messaging.outbox.OutboxService;
import io.psyllabus.platform.messaging.service.MailSenderResolver;
import io.psyllabus.platform.school.entities.School;
import io.psyllabus.platform.school.repository.SchoolRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AccountCredentialServiceImplTest {

    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private UserRepository userRepository;
    private PasswordService passwordService;
    private SchoolRepository schoolRepository;
    private MailSenderResolver mailSenderResolver;
    private OutboxService outboxService;
    private AccountCredentialServiceImpl service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordService = mock(PasswordService.class);
        schoolRepository = mock(SchoolRepository.class);
        mailSenderResolver = mock(MailSenderResolver.class);
        outboxService = mock(OutboxService.class);
        service = new AccountCredentialServiceImpl(userRepository, passwordService, schoolRepository,
                mailSenderResolver, outboxService, mock(AuditService.class));
        ReflectionTestUtils.setField(service, "baseDomain", "psyllabus.test");

        School school = new School();
        school.setName("St Mary's");
        school.setSubdomainPrefix("stmary");
        when(schoolRepository.findByIdCrossTenant(tenantId)).thenReturn(Optional.of(school));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private User user(String email, UserType type) {
        User u = new User();
        u.setId(userId);
        u.setTenantId(tenantId);
        u.setUsername("EMP-1");
        u.setEmail(email);
        u.setFirstName("Jane");
        u.setUserType(type);
        when(userRepository.findById(userId)).thenReturn(Optional.of(u));
        when(userRepository.findByIdAndTenantId(userId, tenantId)).thenReturn(Optional.of(u));
        return u;
    }

    @Test
    void realEmailAndSchoolCanSend_queuesWelcomeWithPassword_andDoesNotReturnIt() {
        user("jane@stmary.ac.ke", UserType.STAFF);
        when(mailSenderResolver.canSendTenantEmail(tenantId)).thenReturn(true);

        CredentialHandover handover = service.deliverInitialCredentials(userId, "Tmp#Pass2word99x");

        assertThat(handover.delivery()).isEqualTo(CredentialDelivery.EMAILED);
        assertThat(handover.initialPassword()).isNull();
        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(outboxService).enqueueEmail(captor.capture());
        EmailMessage sent = captor.getValue();
        assertThat(sent.templateType()).isEqualTo(EmailTemplateType.ACCOUNT_WELCOME);
        assertThat(sent.to()).isEqualTo("jane@stmary.ac.ke");
        assertThat(sent.variables())
                .containsEntry("tempPassword", "Tmp#Pass2word99x")
                .containsEntry("loginId", "EMP-1")
                .containsEntry("loginUrl", "https://stmary.psyllabus.test");
    }

    @Test
    void placeholderEmail_isManualHandover() {
        user("adm1+" + tenantId + AccountCredentialServiceImpl.PLACEHOLDER_EMAIL_DOMAIN, UserType.STUDENT);
        when(mailSenderResolver.canSendTenantEmail(tenantId)).thenReturn(true);

        CredentialHandover handover = service.deliverInitialCredentials(userId, "Tmp#Pass2word99x");

        assertThat(handover.delivery()).isEqualTo(CredentialDelivery.MANUAL);
        assertThat(handover.initialPassword()).isEqualTo("Tmp#Pass2word99x");
        verifyNoInteractions(outboxService);
    }

    @Test
    void schoolWithoutEmailRoute_isManualHandover() {
        user("jane@stmary.ac.ke", UserType.PARENT);
        when(mailSenderResolver.canSendTenantEmail(tenantId)).thenReturn(false);

        assertThat(service.deliverInitialCredentials(userId, "Tmp#Pass2word99x").isManual()).isTrue();
        verifyNoInteractions(outboxService);
    }

    @Test
    void resetCredentials_issuesNewPasswordAndForcesChange() {
        User u = user("jane@stmary.ac.ke", UserType.STAFF);
        u.setMustChangePassword(false);
        TenantContext.setCurrentTenant(tenantId);
        when(passwordService.hashPassword(any())).thenReturn("hash");
        when(mailSenderResolver.canSendTenantEmail(tenantId)).thenReturn(false);

        CredentialHandover handover = service.resetCredentials(userId);

        assertThat(handover.isManual()).isTrue();
        assertThat(handover.initialPassword()).hasSize(16);
        assertThat(u.getMustChangePassword()).isTrue();
        assertThat(u.getHashedPassword()).isEqualTo("hash");
        verify(passwordService).hashPassword(handover.initialPassword());
    }

    @Test
    void resetCredentials_refusesSchoolAdmins() {
        user("admin@stmary.ac.ke", UserType.ADMIN);
        TenantContext.setCurrentTenant(tenantId);

        assertThatThrownBy(() -> service.resetCredentials(userId)).isInstanceOf(ValidationException.class);
        verify(userRepository, never()).save(any());
    }
}
