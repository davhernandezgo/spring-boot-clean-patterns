package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence;

import com.davhernandezgo.cleanpatterns.application.port.out.OrderRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort;
import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;
import com.davhernandezgo.cleanpatterns.domain.model.*;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OrderItemJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OrderJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOrderRepository;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class OrderPersistenceAdapter implements OrderRepositoryPort, OutboxRepositoryPort {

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
        OrderJpaEntity saved = orderRepository.save(entity);
        return toDomainEntity(saved);
    }

    @Override
    public Optional<Order> findById(OrderId id) {
        return orderRepository.findById(id.value()).map(this::toDomainEntity);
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
                "PENDING",
                event.occurredOn() != null ? event.occurredOn() : Instant.now()
            );
            outboxRepository.save(outbox);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize outbox event payload", e);
        }
    }

    private OrderJpaEntity toJpaEntity(Order domain) {
        OrderJpaEntity entity = new OrderJpaEntity(
            domain.getId().value(),
            domain.getCustomerId(),
            domain.getStatus().name(),
            domain.getTotalAmount().amount(),
            domain.getTotalAmount().currency(),
            domain.getCreatedAt(),
            domain.getUpdatedAt()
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
            entity.getUpdatedAt()
        );
    }
}
