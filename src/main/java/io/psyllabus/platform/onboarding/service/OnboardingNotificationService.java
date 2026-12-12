package io.psyllabus.platform.onboarding.service;

import io.psyllabus.platform.auth.entities.User;
import io.psyllabus.platform.school.dto.responses.SchoolOnboardResponse;

/**
 * Queues school-admin onboarding emails. Both go out on the <strong>platform</strong>
 * route (see {@code MailSenderResolver}).
 *
 * <p>Methods write to the transactional outbox, so they must be called inside the
 * transaction that made the change: if it rolls back, no email is sent.
 */
public interface OnboardingNotificationService {

    /** Welcome email with the new school admin's temporary password. */
    void queueAdminWelcome(SchoolOnboardResponse provisioned);

    /** Confirmation after a school admin replaces their temporary password. */
    void queueAdminPasswordSetConfirmation(User admin);
}
