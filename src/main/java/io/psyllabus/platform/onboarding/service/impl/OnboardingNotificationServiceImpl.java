package io.psyllabus.platform.onboarding.service.impl;

import io.psyllabus.platform.auth.entities.User;
import io.psyllabus.platform.auth.enums.UserType;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.enums.EmailTemplateType;
import io.psyllabus.platform.messaging.outbox.OutboxService;
import io.psyllabus.platform.onboarding.service.OnboardingNotificationService;
import io.psyllabus.platform.school.dto.responses.SchoolOnboardResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class OnboardingNotificationServiceImpl implements OnboardingNotificationService {

    private final OutboxService outboxService;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void queueAdminWelcome(SchoolOnboardResponse response) {
        String name = response.adminFirstName() != null ? response.adminFirstName() : "Admin";
        outboxService.enqueueEmail(new EmailMessage(
                UUID.randomUUID().toString(),
                response.schoolId(),
                response.adminEmail(),
                name,
                UserType.ADMIN,
                EmailTemplateType.WELCOME_ADMIN,
                Map.of(
                        "toName", name,
                        "schoolName", response.schoolName(),
                        "adminEmail", response.adminEmail(),
                        "tempPassword", response.adminTempPassword(),
                        "loginUrl", response.portalLoginUrl()
                )
        ));
        log.info("Admin welcome email queued for school={}", response.schoolName());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void queueAdminPasswordSetConfirmation(User admin) {
        outboxService.enqueueEmail(new EmailMessage(
                UUID.randomUUID().toString(),
                admin.getTenantId(),
                admin.getEmail(),
                admin.getFirstName(),
                UserType.ADMIN,
                EmailTemplateType.WELCOME_ADMIN_CONFIRMATION,
                Map.of(
                        "toName", admin.getFirstName(),
                        "email", admin.getEmail()
                )
        ));
        log.info("Admin password-set confirmation queued [userId={}]", admin.getId());
    }
}
