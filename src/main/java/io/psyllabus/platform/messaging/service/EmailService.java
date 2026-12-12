package io.psyllabus.platform.messaging.service;

import io.psyllabus.platform.messaging.dto.EmailMessage;

/**
 * Renders and delivers transactional emails over SMTP.
 *
 * <p>Delivery is synchronous: a call returns only after the SMTP server accepted the
 * message, and any failure is thrown. Callers on the RabbitMQ listener path rely on this
 * so a failed send is retried by the broker and eventually dead-lettered, instead of
 * being acknowledged and lost.
 *
 * <p>Producers never call this directly: they enqueue an {@link EmailMessage} through
 * {@code OutboxService}, and {@code EmailNotificationListener} delegates here.
 */
public interface EmailService {

    /**
     * Render {@code message} and deliver it through {@code route}.
     *
     * @throws io.psyllabus.platform.common.exception.MessagingException if SMTP delivery fails (retryable)
     * @throws EmailRenderException if the template cannot be rendered (not retryable)
     */
    void send(EmailMessage message, MailRoute route);

    /** Deliver an inquiry to the Psyllabus support mailbox through the platform route. */
    void sendToSupport(String from, String subject, String body);
}
