package com.davhernandezgo.cleanpatterns.domain.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderPaidEvent(
    String eventId,
    Instant occurredOn,
    String aggregateId,
    String customerId,
    BigDecimal amount,
    String currency,
    String paymentProvider
) implements DomainEvent {

    public OrderPaidEvent(String aggregateId, String customerId, BigDecimal amount, String currency, String paymentProvider) {
        this(UUID.randomUUID().toString(), Instant.now(), aggregateId, customerId, amount, currency, paymentProvider);
    }

    @Override
    public String aggregateType() {
        return "ORDER";
    }
}
