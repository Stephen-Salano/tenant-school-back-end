package io.psyllabus.platform.messaging.service;

import org.springframework.mail.javamail.JavaMailSender;

/**
 * Which SMTP account and sender identity a message goes out through.
 *
 * @param sender      SMTP sender for the platform account or the tenant's own account
 * @param fromAddress envelope/header from address
 * @param fromName    display name shown to recipients
 * @param replyTo     optional reply-to address (tenant channel config), may be null
 * @param platform    true for the platform route, false for a tenant route
 */
public record MailRoute(
        JavaMailSender sender,
        String fromAddress,
        String fromName,
        String replyTo,
        boolean platform
) {}
