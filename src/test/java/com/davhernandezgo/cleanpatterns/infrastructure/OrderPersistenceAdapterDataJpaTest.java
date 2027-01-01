package com.davhernandezgo.cleanpatterns.infrastructure;

import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery.OrderPage;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort.OutboxRecord;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort.OutboxStats;
import com.davhernandezgo.cleanpatterns.domain.exception.DomainException;
import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.domain.model.OrderItem;
import com.davhernandezgo.cleanpatterns.domain.model.OrderStatus;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.OrderPersistenceAdapter;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOutboxRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(OrderPersistenceAdapter.class)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:adaptertest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class OrderPersistenceAdapterDataJpaTest {

    @TestConfiguration
    static class JacksonTestConfig {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper().registerModule(new JavaTimeModule());
        }
    }

    @Autowired
    private OrderPersistenceAdapter adapter;

    @Autowired
    private SpringDataOutboxRepository outboxRepository;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Optimistic locking rejects stale Order aggregate update with ObjectOptimisticLockingFailureException")
    void shouldRejectStaleOrderUpdateWithOptimisticLockFailure() {
        OrderId id = OrderId.generate();
        Order initial = new Order(
            id,
            "CUST-LOCK",
            List.of(new OrderItem(UUID.randomUUID().toString(), "P1", "Widget", Money.of(25.00, "USD"), 2)),
            "USD"
        );
        Order persisted = adapter.save(initial);
        assertEquals(0L, persisted.getVersion());

        // Simulate two concurrent readers loading the same aggregate snapshot (version=0)
        Order readerA = adapter.findById(id).orElseThrow();
        Order readerB = adapter.findById(id).orElseThrow();

        readerA.markAsPaid("STRIPE");
        Order updatedByA = adapter.save(readerA);
        assertEquals(1L, updatedByA.getVersion());

        // Reader B still holds version=0 -> must fail instead of silently overwriting
        readerB.cancel("Stale cancellation");
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> adapter.save(readerB));
    }

    @Test
    @DisplayName("Replays DEAD_LETTER outbox events back to PENDING and reports accurate stats")
    void shouldReplayDeadLetterEventsAndReportStats() {
        Instant now = Instant.parse("2026-12-19T15:00:00Z");
        OutboxJpaEntity dlq = new OutboxJpaEntity(
            "evt-dlq-1", "ORDER", "ord-1", "OrderPaidEvent", "{}", "PENDING", now.minusSeconds(120)
        );
        dlq.moveToDeadLetter("Broker down", now.minusSeconds(30));

        OutboxJpaEntity processed = new OutboxJpaEntity(
            "evt-proc-1", "ORDER", "ord-2", "OrderCreatedEvent", "{}", "PENDING", now.minusSeconds(100)
        );
        processed.markAsProcessed(now.minusSeconds(20));

        outboxRepository.saveAllAndFlush(List.of(dlq, processed));

        OutboxStats before = adapter.getStats();
        assertEquals(0L, before.pendingCount());
        assertEquals(1L, before.processedCount());
        assertEquals(1L, before.deadLetterCount());

        assertThrows(DomainException.class, () -> adapter.requeueDeadLetterEvent("evt-proc-1", now));

        OutboxRecord replayed = adapter.requeueDeadLetterEvent("evt-dlq-1", now);
        assertEquals("PENDING", replayed.status());
        assertEquals(0, replayed.retryCount());
        assertNull(replayed.lastError());

        OutboxStats after = adapter.getStats();
        assertEquals(1L, after.pendingCount());
        assertEquals(1L, after.processedCount());
        assertEquals(0L, after.deadLetterCount());
    }

    @Test
    @DisplayName("Paginated search filters by customerId and status with hydrated order items")
    void shouldFilterAndPaginateOrdersWithHydratedItems() {
        Order paidOrder = new Order(
            OrderId.generate(),
            "CUST-SEARCH",
            List.of(new OrderItem(UUID.randomUUID().toString(), "P-1", "Node", Money.of(30.00, "USD"), 2)),
            "USD"
        );
        paidOrder.markAsPaid("STRIPE");
        adapter.save(paidOrder);

        Order pendingOrder = new Order(
            OrderId.generate(),
            "CUST-SEARCH",
            List.of(new OrderItem(UUID.randomUUID().toString(), "P-2", "Disk", Money.of(15.00, "USD"), 1)),
            "USD"
        );
        adapter.save(pendingOrder);

        Order otherCustomer = new Order(
            OrderId.generate(),
            "CUST-OTHER",
            List.of(new OrderItem(UUID.randomUUID().toString(), "P-3", "RAM", Money.of(40.00, "USD"), 1)),
            "USD"
        );
        otherCustomer.markAsPaid("PAYPAL");
        adapter.save(otherCustomer);

        OrderPage filtered = adapter.findAll("CUST-SEARCH", OrderStatus.PAID, 0, 10);
        assertEquals(1L, filtered.totalElements());
        assertEquals(1, filtered.items().size());
        assertEquals(paidOrder.getId(), filtered.items().get(0).getId());
        assertEquals(1, filtered.items().get(0).getItems().size());

        OrderPage empty = adapter.findAll("CUST-UNKNOWN", null, 0, 10);
        assertEquals(0L, empty.totalElements());
        assertTrue(empty.items().isEmpty());
    }
}
