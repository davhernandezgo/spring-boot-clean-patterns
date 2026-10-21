package com.davhernandezgo.cleanpatterns.application.port.out;

import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;

public interface OutboxRepositoryPort {
    void save(DomainEvent event);
}
