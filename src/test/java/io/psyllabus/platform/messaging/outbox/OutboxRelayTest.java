package io.psyllabus.platform.messaging.outbox;

import io.psyllabus.platform.auth.enums.UserType;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.enums.EmailTemplateType;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class OutboxRelayTest {

    private OutboxMessage row() {
        EmailMessage payload = new EmailMessage("k", UUID.randomUUID(), "a@b.co", "A", UserType.STAFF,
                EmailTemplateType.ACCOUNT_WELCOME, Map.of());
        return OutboxMessage.builder().id(UUID.randomUUID()).tenantId(payload.tenantId())
                .exchange("ex").routingKey("rk").payload(payload)
                .attempts(0).nextAttemptAt(LocalDateTime.now()).createdAt(LocalDateTime.now()).build();
    }

    @Test
    void publishedRowsAreDeleted() {
        OutboxMessageRepository repo = mock(OutboxMessageRepository.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        OutboxMessage row = row();
        when(repo.lockDueBatch(any(), anyInt())).thenReturn(List.of(row));

        new OutboxRelay(repo, rabbit).relay();

        verify(rabbit).convertAndSend("ex", "rk", row.getPayload());
        verify(repo).delete(row);
    }

    @Test
    void brokerOutageKeepsRowAndBacksOff() {
        OutboxMessageRepository repo = mock(OutboxMessageRepository.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        OutboxMessage row = row();
        when(repo.lockDueBatch(any(), anyInt())).thenReturn(List.of(row));
        doThrow(new AmqpConnectException(new java.net.ConnectException("down")))
                .when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class));

        new OutboxRelay(repo, rabbit).relay();

        verify(repo, never()).delete(any());
        assertThat(row.getAttempts()).isEqualTo(1);
        assertThat(row.getNextAttemptAt()).isAfter(LocalDateTime.now());
        assertThat(row.getLastError()).contains("down");
    }

    @Test
    void backoffIsExponentialAndCapped() {
        assertThat(OutboxRelay.backoff(1)).isEqualTo(Duration.ofSeconds(2));
        assertThat(OutboxRelay.backoff(3)).isEqualTo(Duration.ofSeconds(8));
        assertThat(OutboxRelay.backoff(30)).isEqualTo(OutboxRelay.MAX_BACKOFF);
    }
}
