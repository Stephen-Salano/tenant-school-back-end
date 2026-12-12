package io.psyllabus.platform.messaging.listener;

import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.entities.ProcessedMessage;
import io.psyllabus.platform.messaging.repository.ProcessedMessageRepository;
import io.psyllabus.platform.messaging.service.EmailRenderException;
import io.psyllabus.platform.messaging.service.EmailService;
import io.psyllabus.platform.messaging.service.MailRoute;
import io.psyllabus.platform.messaging.service.MailSenderResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Optional;

import static io.psyllabus.platform.common.config.RabbitMQConstants.EMAIL_QUEUE;

/**
 * Consumes queued emails and delivers them.
 *
 * <p>The message is recorded as processed only after SMTP accepted it. Any delivery
 * failure propagates, so the container's retry template retries it and then dead-letters
 * it to {@code EMAIL_DLQ}; nothing is swallowed. Render failures skip the retries.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EmailNotificationListener {

    private final EmailService emailService;
    private final ProcessedMessageRepository processedMessageRepository;
    private final MailSenderResolver mailSenderResolver;

    @RabbitListener(
            queues = EMAIL_QUEUE,
            containerFactory = "rabbitListenerContainerFactory"
    )
    public void onEmailNotification(EmailMessage message) {
        log.debug("Email message received from queue [to={}, template={}]",
                message.to(), message.templateType());

        if (processedMessageRepository.existsById(message.idempotencyKey())) {
            log.warn("Duplicate email skipped: key={}", message.idempotencyKey());
            return;
        }

        Optional<MailRoute> route = mailSenderResolver.resolve(message);
        if (route.isEmpty()) {
            return; // channel disabled or no tenant key: intentionally not sent
        }

        try {
            emailService.send(message, route.get());
        } catch (EmailRenderException ex) {
            throw new AmqpRejectAndDontRequeueException("Unrenderable email, dead-lettering: " + ex.getMessage(), ex);
        }

        processedMessageRepository.save(ProcessedMessage.builder()
                .idempotencyKey(message.idempotencyKey())
                .tenantId(message.tenantId())
                .messageType("EMAIL")
                .build());
    }
}
