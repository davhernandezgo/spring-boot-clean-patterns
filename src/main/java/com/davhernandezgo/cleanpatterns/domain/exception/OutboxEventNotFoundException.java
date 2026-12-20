package com.davhernandezgo.cleanpatterns.domain.exception;

public class OutboxEventNotFoundException extends DomainException {
    public OutboxEventNotFoundException(String eventId) {
        super("Outbox event not found with ID: " + eventId);
    }
}
