package io.psyllabus.platform.auth.enums;

/** How a first-login password reached (or must reach) the account holder. */
public enum CredentialDelivery {
    /** Queued in the school's welcome email; the password is not returned by the API. */
    EMAILED,
    /** No deliverable email (or the school's email channel is off): an admin hands it over. */
    MANUAL
}
