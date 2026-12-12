package io.psyllabus.platform.auth.dto.responses;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.psyllabus.platform.auth.enums.CredentialDelivery;

/**
 * Result of issuing a first-login password.
 *
 * @param delivery        whether the password was emailed or needs manual handover
 * @param initialPassword present only for {@link CredentialDelivery#MANUAL}; shown once and never stored
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CredentialHandover(CredentialDelivery delivery, String initialPassword) {

    public static CredentialHandover emailed() {
        return new CredentialHandover(CredentialDelivery.EMAILED, null);
    }

    public static CredentialHandover manual(String password) {
        return new CredentialHandover(CredentialDelivery.MANUAL, password);
    }

    public boolean isManual() {
        return delivery == CredentialDelivery.MANUAL;
    }
}
