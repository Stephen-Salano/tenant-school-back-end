package io.psyllabus.platform.messaging.service;

/**
 * The email template could not be rendered. Retrying will not help, so the listener
 * rejects the message straight to the dead-letter queue.
 */
public class EmailRenderException extends RuntimeException {
    public EmailRenderException(String message, Throwable cause) {
        super(message, cause);
    }
}
