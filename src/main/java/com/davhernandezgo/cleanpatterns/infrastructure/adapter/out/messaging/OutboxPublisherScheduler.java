package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.messaging;

import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository.SpringDataOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Transactional Outbox Pattern Publisher.
 * Polling publisher that reads pending outbox events and pushes them to the messaging broker.
 */
@Component
@EnableScheduling
public class OutboxPublisherScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherScheduler.class);
    private final SpringDataOutboxRepository outboxRepository;

    public OutboxPublisherScheduler(SpringDataOutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    @Scheduled(fixedDelayString = "${outbox.poll.interval-ms:5000}")
    @Transactional
    public void publishPendingEvents() {
        List<OutboxJpaEntity> pendingEvents = outboxRepository.findByStatusOrderByCreatedAtAsc("PENDING", PageRequest.of(0, 50));

        if (pendingEvents.isEmpty()) {
            return;
        }

        log.info("Found {} pending Outbox events to publish to event broker", pendingEvents.size());

        for (OutboxJpaEntity event : pendingEvents) {
            try {
                // In production, publish to Kafka: kafkaTemplate.send(event.getAggregateType().toLowerCase() + "-events", event.getPayload());
                log.info("[Outbox -> MessageBroker] Dispatched event ID: {}, Type: {}, Payload: {}",
                    event.getId(), event.getEventType(), event.getPayload());

                event.markAsProcessed();
                outboxRepository.save(event);
            } catch (Exception ex) {
                log.error("Failed to publish outbox event ID: {}", event.getId(), ex);
            }
        }
    }
}
