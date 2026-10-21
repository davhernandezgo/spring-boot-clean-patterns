package com.davhernandezgo.cleanpatterns.domain.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderCreatedEvent(
    String eventId,
    Instant occurredOn,
    String aggregateId,
    String customerId,
    BigDecimal totalAmount,
    String currency
) implements DomainEvent {

    public OrderCreatedEvent(String aggregateId, String customerId, BigDecimal totalAmount, String currency) {
        this(UUID.randomUUID().toString(), Instant.now(), aggregateId, customerId, totalAmount, currency);
    }

    @Override
    public String aggregateType() {
        return "ORDER";
    }
}
