package io.psyllabus.platform.messaging.outbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Moves committed outbox rows to RabbitMQ.
 *
 * <p>Rows are locked with {@code FOR UPDATE SKIP LOCKED}, so several app instances can run
 * the relay without double-sending. A relayed row is deleted. If publishing fails the row
 * stays, with exponential backoff capped at {@link #MAX_BACKOFF}. Delivery is at-least-once;
 * the email listener de-duplicates by idempotency key.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxRelay {

    static final int BATCH_SIZE = 50;
    static final Duration MAX_BACKOFF = Duration.ofMinutes(15);

    private final OutboxMessageRepository repository;
    private final RabbitTemplate rabbitTemplate;

    @Scheduled(fixedDelayString = "${app.outbox.relay-interval-ms:2000}")
    @Transactional
    public void relay() {
        List<OutboxMessage> due = repository.lockDueBatch(LocalDateTime.now(), BATCH_SIZE);
        for (OutboxMessage row : due) {
            try {
                rabbitTemplate.convertAndSend(row.getExchange(), row.getRoutingKey(), row.getPayload());
                repository.delete(row);
            } catch (RuntimeException ex) {
                int attempts = row.getAttempts() + 1;
                row.setAttempts(attempts);
                row.setLastError(truncate(ex.getMessage()));
                row.setNextAttemptAt(LocalDateTime.now().plus(backoff(attempts)));
                log.warn("Outbox relay failed [id={}, attempts={}]: {}", row.getId(), attempts, ex.getMessage());
            }
        }
        if (!due.isEmpty()) {
            log.debug("Outbox relay processed {} message(s)", due.size());
        }
    }

    static Duration backoff(int attempts) {
        long seconds = 1L << Math.min(attempts, 20);
        Duration d = Duration.ofSeconds(seconds);
        return d.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : d;
    }

    private static String truncate(String s) {
        if (s == null) return null;
        return s.length() <= 1000 ? s : s.substring(0, 1000);
    }
}
