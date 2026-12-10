package com.davhernandezgo.cleanpatterns.domain;

import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderCancelledEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderCreatedEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderPaidEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderShippedEvent;
import com.davhernandezgo.cleanpatterns.domain.exception.DomainException;
import com.davhernandezgo.cleanpatterns.domain.model.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OrderTest {

    @Test
    @DisplayName("Should successfully create an order, calculate total amount, and emit OrderCreatedEvent")
    void shouldCreateOrderAndEmitEvent() {
        OrderId id = OrderId.generate();
        OrderItem item1 = new OrderItem(null, "PROD-1", "Go Clean Architecture Book", Money.of(45.00, "USD"), 2);
        OrderItem item2 = new OrderItem(null, "PROD-2", "Spring Boot 3 in Action", Money.of(55.00, "USD"), 1);

        Order order = new Order(id, "CUST-100", List.of(item1, item2), "USD");

        assertEquals(id, order.getId());
        assertEquals("CUST-100", order.getCustomerId());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        // 45.00 * 2 + 55.00 * 1 = 145.00
        assertEquals(new BigDecimal("145.00"), order.getTotalAmount().amount());
        assertEquals("USD", order.getTotalAmount().currency());

        List<DomainEvent> events = order.pullDomainEvents();
        assertEquals(1, events.size());
        assertTrue(events.getFirst() instanceof OrderCreatedEvent);

        OrderCreatedEvent createdEvent = (OrderCreatedEvent) events.getFirst();
        assertEquals(id.value(), createdEvent.aggregateId());
        assertEquals("CUST-100", createdEvent.customerId());
        assertEquals(new BigDecimal("145.00"), createdEvent.totalAmount());
    }

    @Test
    @DisplayName("Should enforce state transitions and emit OrderPaidEvent and OrderCancelledEvent")
    void shouldEnforceStateTransitions() {
        Order order = new Order(
            OrderId.generate(),
            "CUST-101",
            List.of(new OrderItem(null, "P1", "Widget", Money.of(10.0, "USD"), 1)),
            "USD"
        );
        order.pullDomainEvents(); // clear OrderCreatedEvent

        assertEquals(OrderStatus.PENDING, order.getStatus());

        // PENDING -> PAID (Allowed)
        order.markAsPaid("stripe");
        assertEquals(OrderStatus.PAID, order.getStatus());
        List<DomainEvent> paidEvents = order.pullDomainEvents();
        assertEquals(1, paidEvents.size());
        assertInstanceOf(OrderPaidEvent.class, paidEvents.getFirst());
        assertEquals("STRIPE", ((OrderPaidEvent) paidEvents.getFirst()).paymentProvider());

        // PAID -> CANCELLED (Allowed)
        order.cancel("Out of stock");
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        List<DomainEvent> cancelEvents = order.pullDomainEvents();
        assertEquals(1, cancelEvents.size());
        assertInstanceOf(OrderCancelledEvent.class, cancelEvents.getFirst());
        assertEquals("Out of stock", ((OrderCancelledEvent) cancelEvents.getFirst()).reason());

        // CANCELLED -> PAID (Illegal transition)
        assertThrows(DomainException.class, order::markAsPaid);
        assertThrows(DomainException.class, () -> order.cancel("retry"));
    }

    @Test
    @DisplayName("Should throw exception when creating order with empty items")
    void shouldThrowWhenItemsEmpty() {
        assertThrows(DomainException.class, () ->
            new Order(OrderId.generate(), "CUST-1", List.of(), "USD")
        );
    }

    @Test
    @DisplayName("Should ship paid order, emit OrderShippedEvent, and reject terminal transitions")
    void shouldShipPaidOrderAndEmitEvent() {
        Order order = new Order(
            OrderId.generate(),
            "CUST-102",
            List.of(new OrderItem(null, "P2", "Router", Money.of(90.0, "USD"), 1)),
            "USD"
        );
        order.pullDomainEvents();

        // PENDING -> SHIPPED is illegal
        assertThrows(DomainException.class, () -> order.ship("DHL", "TRK-1"));

        order.markAsPaid("PAYPAL");
        order.pullDomainEvents();

        assertThrows(DomainException.class, () -> order.ship(" ", "TRK-1"));
        assertThrows(DomainException.class, () -> order.ship("DHL", ""));

        order.ship("dhl", "TRK-9981");
        assertEquals(OrderStatus.SHIPPED, order.getStatus());

        List<DomainEvent> shippedEvents = order.pullDomainEvents();
        assertEquals(1, shippedEvents.size());
        OrderShippedEvent event = assertInstanceOf(OrderShippedEvent.class, shippedEvents.getFirst());
        assertEquals("DHL", event.carrier());
        assertEquals("TRK-9981", event.trackingNumber());

        // SHIPPED is terminal
        assertThrows(DomainException.class, () -> order.cancel("Too late"));
    }
}
