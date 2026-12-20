package com.davhernandezgo.cleanpatterns.application.port.out;

import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;

import java.time.Instant;
import java.util.List;

public interface OutboxRepositoryPort {
    void save(DomainEvent event);

    List<OutboxRecord> findDeadLetterEvents(int limit);

    OutboxRecord requeueDeadLetterEvent(String eventId, Instant requeuedAt);

    int requeueAllDeadLetterEvents(int limit, Instant requeuedAt);

    OutboxStats getStats();

    record OutboxRecord(
        String id,
        String aggregateType,
        String aggregateId,
        String eventType,
        String payload,
        String status,
        int retryCount,
        String lastError,
        Instant createdAt,
        Instant processedAt
    ) {}

    record OutboxStats(
        long pendingCount,
        long processedCount,
        long deadLetterCount
    ) {}
}
