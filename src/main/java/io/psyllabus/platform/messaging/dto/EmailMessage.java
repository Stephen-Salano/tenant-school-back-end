package io.psyllabus.platform.messaging.dto;

import io.psyllabus.platform.auth.enums.UserType;
import io.psyllabus.platform.messaging.enums.EmailTemplateType;
import java.util.Map;
import java.util.UUID;

/**
 * Payload published to {@code psyllabus.notifications.email} queue.
 *
 * <p>K-DPA note: the only secret {@code variables} may carry is a one-time
 * first-login password ({@code tempPassword}) for the welcome templates. It is
 * held in {@code outbox_messages} only until relayed, is never written to
 * {@code processed_messages}, and stops working once the user sets their own.
 *
 * @param idempotencyKey unique key to prevent duplicate sends
 * @param tenantId school/tenant identifier for plan/quota checks
 * @param to recipient email address
 * @param toName recipient display name (used in template greeting)
 * @param recipientType STUDENT | STAFF | PARENT
 * @param templateType which Thymeleaf template to render
 * @param variables template variables injected into the HTML body
 */
public record EmailMessage(
    String idempotencyKey,
    UUID tenantId,
    String to,
    String toName,
    UserType recipientType,
    EmailTemplateType templateType,
    Map<String, String> variables
) {}
