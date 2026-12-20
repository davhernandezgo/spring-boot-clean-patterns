package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence;

import com.davhernandezgo.cleanpatterns.application.port.out.OrderRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort;
import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;
import com.davhernandezgo.cleanpatterns.domain.exception.DomainException;
import com.davhernandezgo.cleanpatterns.domain.exception.OutboxEventNotFoundException;
import com.davhernandezgo.cleanpatterns.domain.model.*;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OrderItemJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OrderJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOrderRepository;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class OrderPersistenceAdapter implements OrderRepositoryPort, OutboxRepositoryPort {

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_PROCESSED = "PROCESSED";
    private static final String STATUS_DEAD_LETTER = "DEAD_LETTER";

    private final SpringDataOrderRepository orderRepository;
    private final SpringDataOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public OrderPersistenceAdapter(SpringDataOrderRepository orderRepository,
                                   SpringDataOutboxRepository outboxRepository,
                                   ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    public Order save(Order order) {
        OrderJpaEntity entity = toJpaEntity(order);
        OrderJpaEntity saved = orderRepository.saveAndFlush(entity);
        return toDomainEntity(saved);
    }

    @Override
    public Optional<Order> findById(OrderId id) {
        return orderRepository.findByIdWithItems(id.value()).map(this::toDomainEntity);
    }

    @Override
    public void save(DomainEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            OutboxJpaEntity outbox = new OutboxJpaEntity(
                event.eventId() != null ? event.eventId() : UUID.randomUUID().toString(),
                event.aggregateType(),
                event.aggregateId(),
                event.getClass().getSimpleName(),
                payload,
                STATUS_PENDING,
                event.occurredOn() != null ? event.occurredOn() : Instant.now()
            );
            outboxRepository.save(outbox);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize outbox event payload", e);
        }
    }

    @Override
    public List<OutboxRecord> findDeadLetterEvents(int limit) {
        return outboxRepository.findByStatusOrderByCreatedAtAsc(STATUS_DEAD_LETTER, PageRequest.of(0, limit))
            .stream()
            .map(OrderPersistenceAdapter::toOutboxRecord)
            .toList();
    }

    @Override
    public OutboxRecord requeueDeadLetterEvent(String eventId, Instant requeuedAt) {
        OutboxJpaEntity entity = outboxRepository.findById(eventId)
            .orElseThrow(() -> new OutboxEventNotFoundException(eventId));
        try {
            entity.resetForReplay(requeuedAt);
        } catch (IllegalStateException ex) {
            throw new DomainException(ex.getMessage());
        }
        return toOutboxRecord(outboxRepository.save(entity));
    }

    @Override
    public int requeueAllDeadLetterEvents(int limit, Instant requeuedAt) {
        List<OutboxJpaEntity> deadLetters = outboxRepository.findByStatusOrderByCreatedAtAsc(
            STATUS_DEAD_LETTER, PageRequest.of(0, limit)
        );
        for (OutboxJpaEntity entity : deadLetters) {
            entity.resetForReplay(requeuedAt);
        }
        outboxRepository.saveAll(deadLetters);
        return deadLetters.size();
    }

    @Override
    public OutboxStats getStats() {
        return new OutboxStats(
            outboxRepository.countByStatus(STATUS_PENDING),
            outboxRepository.countByStatus(STATUS_PROCESSED),
            outboxRepository.countByStatus(STATUS_DEAD_LETTER)
        );
    }

    private static OutboxRecord toOutboxRecord(OutboxJpaEntity entity) {
        return new OutboxRecord(
            entity.getId(),
            entity.getAggregateType(),
            entity.getAggregateId(),
            entity.getEventType(),
            entity.getPayload(),
            entity.getStatus(),
            entity.getRetryCount(),
            entity.getLastError(),
            entity.getCreatedAt(),
            entity.getProcessedAt()
        );
    }

    private OrderJpaEntity toJpaEntity(Order domain) {
        OrderJpaEntity entity = new OrderJpaEntity(
            domain.getId().value(),
            domain.getCustomerId(),
            domain.getStatus().name(),
            domain.getTotalAmount().amount(),
            domain.getTotalAmount().currency(),
            domain.getCreatedAt(),
            domain.getUpdatedAt(),
            domain.getVersion()
        );

        for (OrderItem item : domain.getItems()) {
            OrderItemJpaEntity itemEntity = new OrderItemJpaEntity(
                item.getId(),
                item.getProductId(),
                item.getProductName(),
                item.getUnitPrice().amount(),
                item.getQuantity()
            );
            entity.addItem(itemEntity);
        }

        return entity;
    }

    private Order toDomainEntity(OrderJpaEntity entity) {
        List<OrderItem> items = entity.getItems().stream()
            .map(item -> new OrderItem(
                item.getId(),
                item.getProductId(),
                item.getProductName(),
                new Money(item.getUnitPrice(), entity.getCurrency()),
                item.getQuantity()
            ))
            .toList();

        return new Order(
            OrderId.of(entity.getId()),
            entity.getCustomerId(),
            OrderStatus.valueOf(entity.getStatus()),
            items,
            new Money(entity.getTotalAmount(), entity.getCurrency()),
            entity.getCreatedAt(),
            entity.getUpdatedAt(),
            entity.getVersion()
        );
    }
}
