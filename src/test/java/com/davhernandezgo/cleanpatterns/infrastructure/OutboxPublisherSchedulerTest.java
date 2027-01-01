package com.davhernandezgo.cleanpatterns.infrastructure;

import com.davhernandezgo.cleanpatterns.application.port.out.EventPublisherPort;
import com.davhernandezgo.cleanpatterns.application.port.out.EventPublisherPort.OutboxMessage;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.messaging.OutboxPublisherScheduler;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOutboxRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherSchedulerTest {

    @Mock
    private SpringDataOutboxRepository outboxRepository;

    @Mock
    private EventPublisherPort eventPublisher;

    private static final Instant FIXED_NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    @DisplayName("Should dispatch ready outbox event via EventPublisherPort and mark PROCESSED")
    void shouldDispatchAndMarkProcessed() {
        OutboxJpaEntity entity = new OutboxJpaEntity(
            "evt-1", "ORDER", "ord-1", "OrderCreatedEvent", "{\"id\":\"ord-1\"}", "PENDING", FIXED_NOW
        );
        when(outboxRepository.findReadyToPublish(eq(FIXED_NOW), any(PageRequest.class))).thenReturn(List.of(entity));

        OutboxPublisherScheduler scheduler = new OutboxPublisherScheduler(outboxRepository, eventPublisher, 3, 1000L, FIXED_CLOCK);
        scheduler.publishPendingEvents();

        verify(eventPublisher).publish(new OutboxMessage("evt-1", "ORDER", "ord-1", "OrderCreatedEvent", "{\"id\":\"ord-1\"}"));
        assertEquals("PROCESSED", entity.getStatus());
        assertEquals(FIXED_NOW, entity.getProcessedAt());
        assertNull(entity.getNextAttemptAt());
        verify(outboxRepository).save(entity);
    }

    @Test
    @DisplayName("Should schedule exponential backoff retry on transient broker failure")
    void shouldScheduleExponentialBackoffOnTransientFailure() {
        OutboxJpaEntity entity = new OutboxJpaEntity(
            "evt-2", "ORDER", "ord-2", "OrderPaidEvent", "{\"id\":\"ord-2\"}", "PENDING", FIXED_NOW
        );
        when(outboxRepository.findReadyToPublish(eq(FIXED_NOW), any(PageRequest.class))).thenReturn(List.of(entity));
        doThrow(new RuntimeException("Kafka broker timeout")).when(eventPublisher).publish(any());

        OutboxPublisherScheduler scheduler = new OutboxPublisherScheduler(outboxRepository, eventPublisher, 3, 2000L, FIXED_CLOCK);
        scheduler.publishPendingEvents();

        assertEquals("PENDING", entity.getStatus());
        assertEquals(1, entity.getRetryCount());
        assertEquals(FIXED_NOW.plusMillis(2000L), entity.getNextAttemptAt());
        assertEquals("Kafka broker timeout", entity.getLastError());

        // Second failure doubles backoff: 2000 * 2^1 = 4000ms
        scheduler.publishPendingEvents();
        assertEquals("PENDING", entity.getStatus());
        assertEquals(2, entity.getRetryCount());
        assertEquals(FIXED_NOW.plusMillis(4000L), entity.getNextAttemptAt());
    }

    @Test
    @DisplayName("Should promote poisoned outbox event to DEAD_LETTER after max retries")
    void shouldPromoteToDeadLetterWhenMaxRetriesReached() {
        OutboxJpaEntity entity = new OutboxJpaEntity(
            "evt-3", "ORDER", "ord-3", "OrderShippedEvent", "{\"id\":\"ord-3\"}", "PENDING", FIXED_NOW
        );
        when(outboxRepository.findReadyToPublish(eq(FIXED_NOW), any(PageRequest.class))).thenReturn(List.of(entity));
        doThrow(new IllegalStateException("Malformed schema")).when(eventPublisher).publish(any());

        OutboxPublisherScheduler scheduler = new OutboxPublisherScheduler(outboxRepository, eventPublisher, 2, 1000L, FIXED_CLOCK);

        scheduler.publishPendingEvents(); // attempt 1/2 -> PENDING retry
        assertEquals("PENDING", entity.getStatus());
        assertEquals(1, entity.getRetryCount());

        scheduler.publishPendingEvents(); // attempt 2/2 -> DEAD_LETTER
        assertEquals("DEAD_LETTER", entity.getStatus());
        assertEquals(2, entity.getRetryCount());
        assertNull(entity.getNextAttemptAt());
        assertEquals(FIXED_NOW, entity.getProcessedAt());
        assertEquals("Malformed schema", entity.getLastError());
    }

    @Test
    @DisplayName("Should increment Micrometer counters for published, retried, and dead-lettered events")
    void shouldRecordOutboxMetrics() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OutboxJpaEntity ok = new OutboxJpaEntity(
            "evt-m1", "ORDER", "ord-m1", "OrderCreatedEvent", "{}", "PENDING", FIXED_NOW
        );
        OutboxJpaEntity fail = new OutboxJpaEntity(
            "evt-m2", "ORDER", "ord-m2", "OrderPaidEvent", "{}", "PENDING", FIXED_NOW
        );
        when(outboxRepository.findReadyToPublish(eq(FIXED_NOW), any(PageRequest.class))).thenReturn(List.of(ok, fail));
        doNothing().when(eventPublisher).publish(argThat(msg -> "evt-m1".equals(msg.eventId())));
        doThrow(new RuntimeException("Transient")).when(eventPublisher).publish(argThat(msg -> "evt-m2".equals(msg.eventId())));

        OutboxPublisherScheduler scheduler = new OutboxPublisherScheduler(outboxRepository, eventPublisher, 1, 1000L, FIXED_CLOCK, registry);
        scheduler.publishPendingEvents();

        assertEquals(1.0, registry.counter("cleanpatterns.outbox.published").count());
        assertEquals(1.0, registry.counter("cleanpatterns.outbox.dead_letter").count());
    }
}
