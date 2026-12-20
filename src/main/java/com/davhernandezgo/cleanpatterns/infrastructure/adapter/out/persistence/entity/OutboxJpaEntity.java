package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "outbox_events")
public class OutboxJpaEntity {

    @Id
    @Column(name = "id", length = 36)
    private String id;

    @Column(name = "aggregate_type", nullable = false, length = 50)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 36)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "payload", nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    public OutboxJpaEntity() {}

    public OutboxJpaEntity(String id, String aggregateType, String aggregateId, String eventType, String payload, String status, Instant createdAt) {
        this.id = id;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = status;
        this.retryCount = 0;
        this.createdAt = createdAt;
    }

    public void markAsProcessed() {
        markAsProcessed(Instant.now());
    }

    public void markAsProcessed(Instant processedAt) {
        this.status = "PROCESSED";
        this.processedAt = processedAt;
        this.nextAttemptAt = null;
        this.lastError = null;
    }

    public void scheduleRetry(String errorMessage, Instant nextAttemptAt) {
        this.retryCount++;
        this.nextAttemptAt = nextAttemptAt;
        this.lastError = truncateError(errorMessage);
    }

    public void moveToDeadLetter(String errorMessage, Instant deadLetteredAt) {
        this.retryCount++;
        this.status = "DEAD_LETTER";
        this.nextAttemptAt = null;
        this.processedAt = deadLetteredAt;
        this.lastError = truncateError(errorMessage);
    }

    public void resetForReplay(Instant requeuedAt) {
        if (!"DEAD_LETTER".equals(this.status)) {
            throw new IllegalStateException("Only DEAD_LETTER outbox events can be replayed; current status: " + this.status);
        }
        this.status = "PENDING";
        this.retryCount = 0;
        this.nextAttemptAt = requeuedAt;
        this.processedAt = null;
        this.lastError = null;
    }

    private static String truncateError(String errorMessage) {
        if (errorMessage == null || errorMessage.isBlank()) {
            return "Unknown publishing error";
        }
        return errorMessage.length() > 1000 ? errorMessage.substring(0, 1000) : errorMessage;
    }

    public String getId() { return id; }
    public String getAggregateType() { return aggregateType; }
    public String getAggregateId() { return aggregateId; }
    public String getEventType() { return eventType; }
    public String getPayload() { return payload; }
    public String getStatus() { return status; }
    public int getRetryCount() { return retryCount; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getProcessedAt() { return processedAt; }
}
