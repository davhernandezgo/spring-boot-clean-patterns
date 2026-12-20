package com.davhernandezgo.cleanpatterns.application;

import com.davhernandezgo.cleanpatterns.application.port.in.OutboxDlqUseCase.OutboxDlqEventView;
import com.davhernandezgo.cleanpatterns.application.port.in.OutboxDlqUseCase.OutboxHealthSnapshot;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort.OutboxRecord;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort.OutboxStats;
import com.davhernandezgo.cleanpatterns.application.service.OutboxDlqApplicationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxDlqApplicationServiceTest {

    @Mock
    private OutboxRepositoryPort outboxRepository;

    private OutboxDlqApplicationService service;

    private static final Instant FIXED_NOW = Instant.parse("2026-12-19T12:00:00Z");

    @BeforeEach
    void setUp() {
        service = new OutboxDlqApplicationService(outboxRepository, Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("Should clamp limit and return DEAD_LETTER events")
    void shouldClampLimitAndListDeadLetters() {
        OutboxRecord record = new OutboxRecord(
            "evt-1", "ORDER", "ord-1", "OrderPaidEvent", "{}", "DEAD_LETTER", 5, "Timeout",
            FIXED_NOW.minusSeconds(60), FIXED_NOW.minusSeconds(5)
        );
        when(outboxRepository.findDeadLetterEvents(200)).thenReturn(List.of(record));

        List<OutboxDlqEventView> result = service.listDeadLetterEvents(999);

        assertEquals(1, result.size());
        assertEquals("evt-1", result.get(0).id());
        assertEquals("DEAD_LETTER", result.get(0).status());
        verify(outboxRepository).findDeadLetterEvents(200);
    }

    @Test
    @DisplayName("Should reject blank eventId and replay valid DEAD_LETTER event")
    void shouldValidateAndReplayDeadLetterEvent() {
        assertThrows(IllegalArgumentException.class, () -> service.replayDeadLetterEvent("   "));

        OutboxRecord replayed = new OutboxRecord(
            "evt-1", "ORDER", "ord-1", "OrderPaidEvent", "{}", "PENDING", 0, null,
            FIXED_NOW.minusSeconds(60), null
        );
        when(outboxRepository.requeueDeadLetterEvent("evt-1", FIXED_NOW)).thenReturn(replayed);

        OutboxDlqEventView view = service.replayDeadLetterEvent(" evt-1 ");

        assertEquals("PENDING", view.status());
        assertEquals(0, view.retryCount());
        assertNull(view.lastError());
    }

    @Test
    @DisplayName("Should return outbox queue health snapshot and batch replay count")
    void shouldReturnHealthAndBatchReplayCount() {
        when(outboxRepository.getStats()).thenReturn(new OutboxStats(4, 12, 2));
        when(outboxRepository.requeueAllDeadLetterEvents(50, FIXED_NOW)).thenReturn(2);

        OutboxHealthSnapshot health = service.getOutboxHealth();
        int replayed = service.replayAllDeadLetterEvents(0);

        assertEquals(4, health.pendingCount());
        assertEquals(12, health.processedCount());
        assertEquals(2, health.deadLetterCount());
        assertEquals(2, replayed);
    }
}
