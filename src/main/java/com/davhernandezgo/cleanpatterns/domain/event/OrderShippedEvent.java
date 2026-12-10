package com.davhernandezgo.cleanpatterns.domain.event;

import java.time.Instant;
import java.util.UUID;

public record OrderShippedEvent(
    String eventId,
    Instant occurredOn,
    String aggregateId,
    String customerId,
    String carrier,
    String trackingNumber
) implements DomainEvent {

    public OrderShippedEvent(String aggregateId, String customerId, String carrier, String trackingNumber) {
        this(UUID.randomUUID().toString(), Instant.now(), aggregateId, customerId, carrier, trackingNumber);
    }

    @Override
    public String aggregateType() {
        return "ORDER";
    }
}
