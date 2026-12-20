package com.davhernandezgo.cleanpatterns.domain.model;

import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderCancelledEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderCreatedEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderPaidEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderShippedEvent;
import com.davhernandezgo.cleanpatterns.domain.exception.DomainException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Order Aggregate Root.
 * Pure business logic with zero framework dependencies.
 */
public class Order {
    private final OrderId id;
    private final String customerId;
    private OrderStatus status;
    private final List<OrderItem> items;
    private Money totalAmount;
    private final Instant createdAt;
    private Instant updatedAt;
    private final Long version;

    private final List<DomainEvent> domainEvents = new ArrayList<>();

    public Order(OrderId id, String customerId, List<OrderItem> items, String currency) {
        this.id = Objects.requireNonNull(id, "OrderId is required");
        this.customerId = Objects.requireNonNull(customerId, "CustomerId is required");
        if (items == null || items.isEmpty()) {
            throw new DomainException("An order must contain at least one item");
        }
        this.items = new ArrayList<>(items);
        this.status = OrderStatus.PENDING;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
        this.version = null;
        this.totalAmount = calculateTotal(currency);

        // Record Domain Event
        recordEvent(new OrderCreatedEvent(id.value(), customerId, totalAmount.amount(), totalAmount.currency()));
    }

    // Reconstitution constructor for persistence adapter
    public Order(OrderId id, String customerId, OrderStatus status, List<OrderItem> items, Money totalAmount, Instant createdAt, Instant updatedAt) {
        this(id, customerId, status, items, totalAmount, createdAt, updatedAt, null);
    }

    public Order(OrderId id, String customerId, OrderStatus status, List<OrderItem> items, Money totalAmount, Instant createdAt, Instant updatedAt, Long version) {
        this.id = id;
        this.customerId = customerId;
        this.status = status;
        this.items = new ArrayList<>(items);
        this.totalAmount = totalAmount;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    private Money calculateTotal(String currency) {
        Money total = Money.zero(currency);
        for (OrderItem item : items) {
            total = total.add(item.calculateSubtotal());
        }
        return total;
    }

    public void markAsPaid() {
        markAsPaid("DEFAULT");
    }

    public void markAsPaid(String paymentProvider) {
        this.status.validateTransitionTo(OrderStatus.PAID);
        String provider = (paymentProvider == null || paymentProvider.isBlank()) ? "DEFAULT" : paymentProvider.trim().toUpperCase();
        this.status = OrderStatus.PAID;
        this.updatedAt = Instant.now();
        recordEvent(new OrderPaidEvent(id.value(), customerId, totalAmount.amount(), totalAmount.currency(), provider));
    }

    public void cancel() {
        cancel("Customer requested cancellation");
    }

    public void cancel(String reason) {
        this.status.validateTransitionTo(OrderStatus.CANCELLED);
        String effectiveReason = (reason == null || reason.isBlank()) ? "Customer requested cancellation" : reason.trim();
        this.status = OrderStatus.CANCELLED;
        this.updatedAt = Instant.now();
        recordEvent(new OrderCancelledEvent(id.value(), customerId, effectiveReason));
    }

    public void ship(String carrier, String trackingNumber) {
        this.status.validateTransitionTo(OrderStatus.SHIPPED);
        if (carrier == null || carrier.isBlank()) {
            throw new DomainException("Shipping carrier is required");
        }
        if (trackingNumber == null || trackingNumber.isBlank()) {
            throw new DomainException("Tracking number is required");
        }
        this.status = OrderStatus.SHIPPED;
        this.updatedAt = Instant.now();
        recordEvent(new OrderShippedEvent(id.value(), customerId, carrier.trim().toUpperCase(), trackingNumber.trim()));
    }

    protected void recordEvent(DomainEvent event) {
        domainEvents.add(event);
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = new ArrayList<>(this.domainEvents);
        this.domainEvents.clear();
        return events;
    }

    public OrderId getId() { return id; }
    public String getCustomerId() { return customerId; }
    public OrderStatus getStatus() { return status; }
    public List<OrderItem> getItems() { return Collections.unmodifiableList(items); }
    public Money getTotalAmount() { return totalAmount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }
}
