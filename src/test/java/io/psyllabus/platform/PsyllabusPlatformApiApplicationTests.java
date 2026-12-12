package io.psyllabus.platform;

import io.psyllabus.platform.auth.enums.UserType;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.enums.EmailTemplateType;
import io.psyllabus.platform.messaging.outbox.OutboxMessageRepository;
import io.psyllabus.platform.messaging.outbox.OutboxService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Fresh install: an empty PostgreSQL database is migrated by Flyway from V1, and the
 * application context then starts with {@code ddl-auto=validate}, proving the migrations
 * produce exactly the schema the entities expect. Skipped when Docker is unavailable.
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "app.outbox.relay-interval-ms=3600000"
})
@Testcontainers(disabledWithoutDocker = true)
class PsyllabusPlatformApiApplicationTests {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    Flyway flyway;

    @Autowired
    OutboxService outboxService;

    @Autowired
    OutboxMessageRepository outboxRepository;

    @Autowired
    TransactionTemplate tx;

    private static EmailMessage email() {
        return new EmailMessage(UUID.randomUUID().toString(), UUID.randomUUID(), "g@x.co", "G",
                UserType.PARENT, EmailTemplateType.ACCOUNT_WELCOME, Map.of("tempPassword", "Tmp#Pass2word99x"));
    }

    @Test
    void outboxRowRollsBackWithItsTransaction_andPersistsOnCommit() {
        outboxRepository.deleteAll();

        // e.g. guardian 2 fails after guardian 1 was created: the whole CSV row rolls back
        tx.executeWithoutResult(status -> {
            outboxService.enqueueEmail(email());
            status.setRollbackOnly();
        });
        assertThat(outboxRepository.count()).isZero();

        tx.executeWithoutResult(status -> outboxService.enqueueEmail(email()));
        assertThat(outboxRepository.findAll())
                .singleElement()
                .satisfies(row -> assertThat(row.getPayload().variables()).containsKey("tempPassword"));
        outboxRepository.deleteAll();
    }

    @Test
    void outboxRequiresCallerTransaction() {
        assertThatThrownBy(() -> outboxService.enqueueEmail(email()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void contextLoadsOnFreshlyMigratedDatabase() {
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("21");
    }
}
