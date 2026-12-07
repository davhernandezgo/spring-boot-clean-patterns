package com.davhernandezgo.cleanpatterns.domain.event;

import java.time.Instant;
import java.util.UUID;

public record OrderCancelledEvent(
    String eventId,
    Instant occurredOn,
    String aggregateId,
    String customerId,
    String reason
) implements DomainEvent {

    public OrderCancelledEvent(String aggregateId, String customerId, String reason) {
        this(UUID.randomUUID().toString(), Instant.now(), aggregateId, customerId, reason);
    }

    @Override
    public String aggregateType() {
        return "ORDER";
    }
}
