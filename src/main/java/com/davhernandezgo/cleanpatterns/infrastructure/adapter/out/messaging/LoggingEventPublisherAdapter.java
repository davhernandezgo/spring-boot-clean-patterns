package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.messaging;

import com.davhernandezgo.cleanpatterns.application.port.out.EventPublisherPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default broker adapter that logs dispatched domain events.
 * Replace or decorate with a KafkaTemplate / RabbitTemplate implementation in production.
 */
@Component
public class LoggingEventPublisherAdapter implements EventPublisherPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingEventPublisherAdapter.class);

    @Override
    public void publish(OutboxMessage message) {
        log.info("[Outbox -> MessageBroker] Dispatched event ID: {}, Aggregate: {}:{}, Type: {}, Payload: {}",
            message.eventId(), message.aggregateType(), message.aggregateId(), message.eventType(), message.payload());
    }
}
