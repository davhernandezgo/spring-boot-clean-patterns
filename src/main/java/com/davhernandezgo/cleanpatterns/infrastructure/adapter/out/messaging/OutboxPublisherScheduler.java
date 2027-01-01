package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.messaging;

import com.davhernandezgo.cleanpatterns.application.port.out.EventPublisherPort;
import com.davhernandezgo.cleanpatterns.application.port.out.EventPublisherPort.OutboxMessage;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOutboxRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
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
    private final Counter publishedCounter;
    private final Counter retriedCounter;
    private final Counter deadLetterCounter;

    @Autowired
    public OutboxPublisherScheduler(
            SpringDataOutboxRepository outboxRepository,
            EventPublisherPort eventPublisher,
            MeterRegistry meterRegistry,
            @Value("${outbox.poll.max-retries:5}") int maxRetries,
            @Value("${outbox.poll.base-backoff-ms:2000}") long baseBackoffMs) {
        this(outboxRepository, eventPublisher, maxRetries, baseBackoffMs, Clock.systemUTC(), meterRegistry);
    }

    public OutboxPublisherScheduler(
            SpringDataOutboxRepository outboxRepository,
            EventPublisherPort eventPublisher,
            int maxRetries,
            long baseBackoffMs,
            Clock clock) {
        this(outboxRepository, eventPublisher, maxRetries, baseBackoffMs, clock, new SimpleMeterRegistry());
    }

    public OutboxPublisherScheduler(
            SpringDataOutboxRepository outboxRepository,
            EventPublisherPort eventPublisher,
            int maxRetries,
            long baseBackoffMs,
            Clock clock,
            MeterRegistry meterRegistry) {
        this.outboxRepository = outboxRepository;
        this.eventPublisher = eventPublisher;
        this.maxRetries = Math.max(1, maxRetries);
        this.baseBackoffMs = Math.max(100L, baseBackoffMs);
        this.clock = clock;
        MeterRegistry registry = meterRegistry != null ? meterRegistry : new SimpleMeterRegistry();
        this.publishedCounter = Counter.builder("cleanpatterns.outbox.published")
            .description("Total outbox events published successfully")
            .register(registry);
        this.retriedCounter = Counter.builder("cleanpatterns.outbox.retried")
            .description("Total outbox publish attempts scheduled for backoff retry")
            .register(registry);
        this.deadLetterCounter = Counter.builder("cleanpatterns.outbox.dead_letter")
            .description("Total outbox events moved to DEAD_LETTER")
            .register(registry);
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
                publishedCounter.increment();
            } catch (Exception ex) {
                int attempt = event.getRetryCount() + 1;
                if (attempt >= maxRetries) {
                    log.error("Outbox event {} exceeded max retries ({}), moving to DEAD_LETTER", event.getId(), maxRetries, ex);
                    event.moveToDeadLetter(ex.getMessage(), now);
                    deadLetterCounter.increment();
                } else {
                    long backoffMs = baseBackoffMs * (1L << Math.min(event.getRetryCount(), 10));
                    Instant nextAttempt = now.plusMillis(backoffMs);
                    log.warn("Outbox event {} failed on attempt {}/{}, scheduling retry at {}",
                        event.getId(), attempt, maxRetries, nextAttempt, ex);
                    event.scheduleRetry(ex.getMessage(), nextAttempt);
                    retriedCounter.increment();
                }
                outboxRepository.save(event);
            }
        }
    }
}
