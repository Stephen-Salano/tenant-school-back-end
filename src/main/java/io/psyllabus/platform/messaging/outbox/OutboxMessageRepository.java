package io.psyllabus.platform.messaging.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface OutboxMessageRepository extends JpaRepository<OutboxMessage, UUID> {

    /** Due rows, locked for this relay instance; rows locked by another instance are skipped. */
    @Query(value = """
            SELECT * FROM outbox_messages
            WHERE next_attempt_at <= :now
            ORDER BY created_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxMessage> lockDueBatch(@Param("now") LocalDateTime now, @Param("limit") int limit);
}
