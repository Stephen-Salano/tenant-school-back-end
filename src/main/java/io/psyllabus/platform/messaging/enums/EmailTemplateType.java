package io.psyllabus.platform.messaging.enums;

/**
 * Maps each notification event to a Thymeleaf template file.
 * Template files live in {@code resources/templates/emails/}.
 * 
 * <p>Platform templates are routed by {@code MailSenderResolver}; all others use the school's own key.
 */
public enum EmailTemplateType {
    PASSWORD_RESET ("password-reset"),
    IMPORT_COMPLETE_SUMMARY ("import-complete-summary"), // sent to admin
    IMPORT_FAILED ("import-failed"), // sent to admin
    SYSTEM_NOTIFICATION ("system-notification"), // Generic 1:1 internal
    WELCOME_ADMIN ("welcome-admin"), // sent to school admin on provisioning (platform key)
    WELCOME_ADMIN_CONFIRMATION ("welcome-admin-confirmation"), // sent after admin resets password
    ACCOUNT_WELCOME ("account-welcome"); // first-login credentials for staff, students and guardians (school key)

    /** Matches the .html filename under templates/emails/. */
    public final String templateName;

    EmailTemplateType(String templateName) {
        this.templateName = templateName;
    }
}
