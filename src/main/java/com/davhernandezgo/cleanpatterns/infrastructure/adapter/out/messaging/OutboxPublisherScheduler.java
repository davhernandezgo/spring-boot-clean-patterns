package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.messaging;

import com.davhernandezgo.cleanpatterns.application.port.out.EventPublisherPort;
import com.davhernandezgo.cleanpatterns.application.port.out.EventPublisherPort.OutboxMessage;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Transactional Outbox Pattern Publisher with Exponential Backoff Retry and Dead-Letter Queue (DLQ).
 * Polls due PENDING outbox events, dispatches via {@link EventPublisherPort}, and isolates poisoned
 * events with backoff or DLQ promotion to prevent head-of-line blocking.
 */
@Component
@EnableScheduling
public class OutboxPublisherScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherScheduler.class);

    private final SpringDataOutboxRepository outboxRepository;
    private final EventPublisherPort eventPublisher;
    private final int maxRetries;
    private final long baseBackoffMs;
    private final Clock clock;

    @Autowired
    public OutboxPublisherScheduler(
            SpringDataOutboxRepository outboxRepository,
            EventPublisherPort eventPublisher,
            @Value("${outbox.poll.max-retries:5}") int maxRetries,
            @Value("${outbox.poll.base-backoff-ms:2000}") long baseBackoffMs) {
        this(outboxRepository, eventPublisher, maxRetries, baseBackoffMs, Clock.systemUTC());
    }

    public OutboxPublisherScheduler(
            SpringDataOutboxRepository outboxRepository,
            EventPublisherPort eventPublisher,
            int maxRetries,
            long baseBackoffMs,
            Clock clock) {
        this.outboxRepository = outboxRepository;
        this.eventPublisher = eventPublisher;
        this.maxRetries = Math.max(1, maxRetries);
        this.baseBackoffMs = Math.max(100L, baseBackoffMs);
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${outbox.poll.interval-ms:5000}")
    @Transactional
    public void publishPendingEvents() {
        Instant now = clock.instant();
        List<OutboxJpaEntity> pendingEvents = outboxRepository.findReadyToPublish(now, PageRequest.of(0, 50));

        if (pendingEvents.isEmpty()) {
            return;
        }

        log.info("Found {} ready Outbox events to publish to event broker", pendingEvents.size());

        for (OutboxJpaEntity event : pendingEvents) {
            try {
                eventPublisher.publish(new OutboxMessage(
                    event.getId(),
                    event.getAggregateType(),
                    event.getAggregateId(),
                    event.getEventType(),
                    event.getPayload()
                ));
                event.markAsProcessed(now);
                outboxRepository.save(event);
            } catch (Exception ex) {
                int attempt = event.getRetryCount() + 1;
                if (attempt >= maxRetries) {
                    log.error("Outbox event {} exceeded max retries ({}), moving to DEAD_LETTER", event.getId(), maxRetries, ex);
                    event.moveToDeadLetter(ex.getMessage(), now);
                } else {
                    long backoffMs = baseBackoffMs * (1L << Math.min(event.getRetryCount(), 10));
                    Instant nextAttempt = now.plusMillis(backoffMs);
                    log.warn("Outbox event {} failed on attempt {}/{}, scheduling retry at {}",
                        event.getId(), attempt, maxRetries, nextAttempt, ex);
                    event.scheduleRetry(ex.getMessage(), nextAttempt);
                }
                outboxRepository.save(event);
            }
        }
    }
}
