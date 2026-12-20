package com.davhernandezgo.cleanpatterns.application.port.in;

import java.time.Instant;
import java.util.List;

public interface OutboxDlqUseCase {

    List<OutboxDlqEventView> listDeadLetterEvents(int limit);

    OutboxDlqEventView replayDeadLetterEvent(String eventId);

    int replayAllDeadLetterEvents(int limit);

    OutboxHealthSnapshot getOutboxHealth();

    record OutboxDlqEventView(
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

    record OutboxHealthSnapshot(
        long pendingCount,
        long processedCount,
        long deadLetterCount
    ) {}
}
