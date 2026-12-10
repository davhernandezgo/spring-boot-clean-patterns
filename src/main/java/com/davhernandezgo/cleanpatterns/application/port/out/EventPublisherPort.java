package com.davhernandezgo.cleanpatterns.application.port.out;

/**
 * Outbound SPI port for publishing outbox domain events to an external message broker
 * (e.g. Kafka, RabbitMQ, SNS) without coupling the scheduler to transport details.
 */
public interface EventPublisherPort {

    void publish(OutboxMessage message);

    record OutboxMessage(
        String eventId,
        String aggregateType,
        String aggregateId,
        String eventType,
        String payload
    ) {}
}
