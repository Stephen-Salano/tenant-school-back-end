package io.psyllabus.platform.auth.services;

import io.psyllabus.platform.audit.enums.AuditAction;
import io.psyllabus.platform.audit.service.AuditService;
import io.psyllabus.platform.auth.dto.responses.CredentialHandover;
import io.psyllabus.platform.auth.entities.User;
import io.psyllabus.platform.auth.enums.UserType;
import io.psyllabus.platform.auth.repository.UserRepository;
import io.psyllabus.platform.common.exception.ResourceNotFoundException;
import io.psyllabus.platform.common.exception.ValidationException;
import io.psyllabus.platform.common.util.TemporaryPasswordGenerator;
import io.psyllabus.platform.common.util.TenantContext;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.enums.EmailTemplateType;
import io.psyllabus.platform.messaging.outbox.OutboxService;
import io.psyllabus.platform.messaging.service.MailSenderResolver;
import io.psyllabus.platform.school.entities.School;
import io.psyllabus.platform.school.repository.SchoolRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountCredentialServiceImpl implements AccountCredentialService {

    /** Domain of the placeholder addresses given to accounts without a real email. */
    public static final String PLACEHOLDER_EMAIL_DOMAIN = "@noemail.psyllabus.internal";

    private static final Set<UserType> RESETTABLE = Set.of(UserType.STAFF, UserType.STUDENT, UserType.PARENT);

    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final SchoolRepository schoolRepository;
    private final MailSenderResolver mailSenderResolver;
    private final OutboxService outboxService;
    private final AuditService auditService;

    @Value("${tenant.domain.base:psyllabus.co.ke}")
    private String baseDomain;

    @Override
    public String newTemporaryPassword() {
        return TemporaryPasswordGenerator.generate();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CredentialHandover deliverInitialCredentials(UUID userId, String tempPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        return deliver(user, tempPassword);
    }

    private CredentialHandover deliver(User user, String tempPassword) {
        UUID tenantId = user.getTenantId();
        if (!hasDeliverableEmail(user.getEmail()) || !mailSenderResolver.canSendTenantEmail(tenantId)) {
            log.info("Credentials need manual handover [userId={}, type={}]", user.getId(), user.getUserType());
            return CredentialHandover.manual(tempPassword);
        }

        School school = schoolRepository.findByIdCrossTenant(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("School not found for tenant " + tenantId));

        outboxService.enqueueEmail(new EmailMessage(
                UUID.randomUUID().toString(),
                tenantId,
                user.getEmail(),
                user.getFirstName(),
                user.getUserType(),
                EmailTemplateType.ACCOUNT_WELCOME,
                Map.of(
                        "toName", user.getFirstName(),
                        "schoolName", school.getName(),
                        "roleLabel", roleLabel(user.getUserType()),
                        "loginId", user.getUsername(),
                        "tempPassword", tempPassword,
                        "loginUrl", portalUrl(school)
                )
        ));
        log.info("Welcome credentials queued [userId={}, type={}]", user.getId(), user.getUserType());
        return CredentialHandover.emailed();
    }

    @Override
    @Transactional
    @CacheEvict(value = "userClaims", key = "#userId")
    public CredentialHandover resetCredentials(UUID userId) {
        UUID tenantId = TenantContext.getCurrentTenantId();
        User user = userRepository.findByIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!RESETTABLE.contains(user.getUserType())) {
            throw new ValidationException("Credentials can only be reset for staff, students and guardians");
        }

        String tempPassword = newTemporaryPassword();
        user.setHashedPassword(passwordService.hashPassword(tempPassword));
        user.setMustChangePassword(true);
        userRepository.save(user);

        auditService.log(AuditAction.UPDATE, "USER", user.getId(), "Login credentials reset by admin");
        return deliver(user, tempPassword);
    }

    static boolean hasDeliverableEmail(String email) {
        return email != null && !email.isBlank()
                && !email.toLowerCase(Locale.ROOT).endsWith(PLACEHOLDER_EMAIL_DOMAIN);
    }

    private String portalUrl(School school) {
        if (school.getSubdomainPrefix() != null && !school.getSubdomainPrefix().isBlank()) {
            return "https://" + school.getSubdomainPrefix() + "." + baseDomain;
        }
        return "https://" + school.getCustomDomain();
    }

    private static String roleLabel(UserType type) {
        return switch (type) {
            case STAFF -> "staff";
            case STUDENT -> "student";
            case PARENT -> "parent/guardian";
            default -> "account";
        };
    }
}
