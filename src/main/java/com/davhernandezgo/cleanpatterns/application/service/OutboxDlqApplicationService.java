package com.davhernandezgo.cleanpatterns.application.service;

import com.davhernandezgo.cleanpatterns.application.port.in.OutboxDlqUseCase;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort.OutboxRecord;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort.OutboxStats;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class OutboxDlqApplicationService implements OutboxDlqUseCase {

    private static final int MAX_LIMIT = 200;

    private final OutboxRepositoryPort outboxRepository;
    private final Clock clock;

    @Autowired
    public OutboxDlqApplicationService(OutboxRepositoryPort outboxRepository) {
        this(outboxRepository, Clock.systemUTC());
    }

    public OutboxDlqApplicationService(OutboxRepositoryPort outboxRepository, Clock clock) {
        this.outboxRepository = outboxRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OutboxDlqEventView> listDeadLetterEvents(int limit) {
        return outboxRepository.findDeadLetterEvents(clampLimit(limit)).stream()
            .map(OutboxDlqApplicationService::toView)
            .toList();
    }

    @Override
    @Transactional
    public OutboxDlqEventView replayDeadLetterEvent(String eventId) {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("Outbox eventId must not be blank");
        }
        OutboxRecord replayed = outboxRepository.requeueDeadLetterEvent(eventId.trim(), clock.instant());
        return toView(replayed);
    }

    @Override
    @Transactional
    public int replayAllDeadLetterEvents(int limit) {
        return outboxRepository.requeueAllDeadLetterEvents(clampLimit(limit), clock.instant());
    }

    @Override
    @Transactional(readOnly = true)
    public OutboxHealthSnapshot getOutboxHealth() {
        OutboxStats stats = outboxRepository.getStats();
        return new OutboxHealthSnapshot(stats.pendingCount(), stats.processedCount(), stats.deadLetterCount());
    }

    private static int clampLimit(int limit) {
        if (limit <= 0) {
            return 50;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private static OutboxDlqEventView toView(OutboxRecord record) {
        return new OutboxDlqEventView(
            record.id(),
            record.aggregateType(),
            record.aggregateId(),
            record.eventType(),
            record.payload(),
            record.status(),
            record.retryCount(),
            record.lastError(),
            record.createdAt(),
            record.processedAt()
        );
    }
}
