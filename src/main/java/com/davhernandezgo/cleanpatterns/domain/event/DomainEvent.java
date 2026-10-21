package com.davhernandezgo.cleanpatterns.domain.event;

import java.time.Instant;

public interface DomainEvent {
    String eventId();
    Instant occurredOn();
    String aggregateType();
    String aggregateId();
}
