package io.psyllabus.platform.messaging.outbox;

import io.psyllabus.platform.common.config.RabbitMQConstants;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Queues an email inside the caller's transaction. If that transaction rolls back
 * (for example a failed CSV row), the email is never sent; if it commits, the
 * {@link OutboxRelay} delivers it to RabbitMQ even if the broker is briefly down.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OutboxService {

    public static final String EMAIL_ROUTING_KEY = "notification.email.welcome";

    private final OutboxMessageRepository repository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueEmail(EmailMessage message) {
        LocalDateTime now = LocalDateTime.now();
        repository.save(OutboxMessage.builder()
                .id(UUID.randomUUID())
                .tenantId(message.tenantId())
                .exchange(RabbitMQConstants.NOTIFICATIONS_EXCHANGE)
                .routingKey(EMAIL_ROUTING_KEY)
                .payload(message)
                .attempts(0)
                .nextAttemptAt(now)
                .createdAt(now)
                .build());
        log.debug("Email queued in outbox [template={}, key={}]", message.templateType(), message.idempotencyKey());
    }
}
