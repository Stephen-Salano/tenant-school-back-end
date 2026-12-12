package io.psyllabus.platform.auth.services;

import io.psyllabus.platform.auth.dto.responses.CredentialHandover;

import java.util.UUID;

/**
 * Issues and delivers first-login passwords for accounts created on someone's behalf
 * (staff, students, guardians).
 */
public interface AccountCredentialService {

    /** A fresh policy-compliant temporary password. */
    String newTemporaryPassword();

    /**
     * Emails {@code tempPassword} to the user when the school can send email to a real
     * address; otherwise returns it for manual handover. Must run inside the transaction
     * that created the account, so a rollback also cancels the email.
     */
    CredentialHandover deliverInitialCredentials(UUID userId, String tempPassword);

    /**
     * Admin action: replaces the user's password with a new temporary one, forces a change
     * on next login, and delivers it as {@link #deliverInitialCredentials} does.
     */
    CredentialHandover resetCredentials(UUID userId);
}
