package com.davhernandezgo.cleanpatterns.infrastructure;

import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOutboxRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:outboxtest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class OutboxRepositoryDataJpaTest {

    @Autowired
    private SpringDataOutboxRepository outboxRepository;

    @Test
    @DisplayName("findReadyToPublish returns due PENDING events in FIFO order and skips future backoff/DLQ events")
    void shouldFilterDueOutboxEventsInFifoOrder() {
        Instant now = Instant.parse("2026-12-10T12:00:00Z");

        OutboxJpaEntity freshDue = new OutboxJpaEntity(
            "evt-fresh", "ORDER", "ord-1", "OrderCreatedEvent", "{}", "PENDING", now.minusSeconds(30)
        );
        OutboxJpaEntity retryDue = new OutboxJpaEntity(
            "evt-retry-due", "ORDER", "ord-2", "OrderPaidEvent", "{}", "PENDING", now.minusSeconds(20)
        );
        retryDue.scheduleRetry("transient error", now.minusSeconds(1));

        OutboxJpaEntity retryFuture = new OutboxJpaEntity(
            "evt-retry-future", "ORDER", "ord-3", "OrderPaidEvent", "{}", "PENDING", now.minusSeconds(40)
        );
        retryFuture.scheduleRetry("backed off", now.plusSeconds(60));

        OutboxJpaEntity deadLetter = new OutboxJpaEntity(
            "evt-dlq", "ORDER", "ord-4", "OrderCancelledEvent", "{}", "PENDING", now.minusSeconds(50)
        );
        deadLetter.moveToDeadLetter("poison", now.minusSeconds(10));

        outboxRepository.saveAll(List.of(freshDue, retryDue, retryFuture, deadLetter));

        List<OutboxJpaEntity> ready = outboxRepository.findReadyToPublish(now, PageRequest.of(0, 50));

        assertEquals(2, ready.size());
        assertEquals("evt-fresh", ready.get(0).getId());
        assertEquals("evt-retry-due", ready.get(1).getId());
    }
}
