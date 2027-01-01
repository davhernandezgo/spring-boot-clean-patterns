package com.davhernandezgo.cleanpatterns.application;

import com.davhernandezgo.cleanpatterns.application.port.in.CancelOrderUseCase.CancelOrderCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase.CreateOrderCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase.CreateOrderItemCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.PayOrderUseCase.PayOrderCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery.OrderPage;
import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery.SearchOrdersCriteria;
import com.davhernandezgo.cleanpatterns.application.port.in.ShipOrderUseCase.ShipOrderCommand;
import com.davhernandezgo.cleanpatterns.application.port.out.OrderMetricsPort;
import com.davhernandezgo.cleanpatterns.application.port.out.OrderRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.PaymentGatewayPort;
import com.davhernandezgo.cleanpatterns.application.service.OrderApplicationService;
import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderCancelledEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderPaidEvent;
import com.davhernandezgo.cleanpatterns.domain.event.OrderShippedEvent;
import com.davhernandezgo.cleanpatterns.domain.exception.DomainException;
import com.davhernandezgo.cleanpatterns.domain.exception.OrderNotFoundException;
import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.domain.model.OrderItem;
import com.davhernandezgo.cleanpatterns.domain.model.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderApplicationServiceTest {

    @Mock
    private OrderRepositoryPort orderRepository;

    @Mock
    private OutboxRepositoryPort outboxRepository;

    @Mock
    private PaymentGatewayPort paymentGateway;

    @Mock
    private OrderMetricsPort orderMetrics;

    private OrderApplicationService service;

    @BeforeEach
    void setUp() {
        service = new OrderApplicationService(orderRepository, outboxRepository, paymentGateway, orderMetrics);
    }

    @Test
    @DisplayName("Should create order and persist outbox event atomically")
    void shouldCreateOrderAndPersistOutboxEvent() {
        CreateOrderCommand command = new CreateOrderCommand(
            "CUST-200",
            "USD",
            List.of(new CreateOrderItemCommand("PROD-99", "Cloud Server", new BigDecimal("120.00"), 1))
        );

        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OrderId orderId = service.createOrder(command);

        assertNotNull(orderId);
        assertNotNull(orderId.value());

        // Verify Order persisted
        verify(orderRepository, times(1)).save(any(Order.class));

        // Verify Outbox event persisted
        ArgumentCaptor<DomainEvent> eventCaptor = ArgumentCaptor.forClass(DomainEvent.class);
        verify(outboxRepository, times(1)).save(eventCaptor.capture());

        DomainEvent savedEvent = eventCaptor.getValue();
        assertEquals("ORDER", savedEvent.aggregateType());
        assertEquals(orderId.value(), savedEvent.aggregateId());
        verify(orderMetrics).recordOrderCreated("USD");
    }

    @Test
    @DisplayName("Should validate search pagination bounds and delegate trimmed customerId filter")
    void shouldSearchOrdersAndValidatePagination() {
        assertThrows(DomainException.class, () -> service.searchOrders(null));
        assertThrows(DomainException.class, () -> service.searchOrders(new SearchOrdersCriteria("CUST-1", null, -1, 10)));
        assertThrows(DomainException.class, () -> service.searchOrders(new SearchOrdersCriteria("CUST-1", null, 0, 101)));

        OrderPage expected = new OrderPage(List.of(), 0, 20, 0L, 0);
        when(orderRepository.findAll("CUST-1", OrderStatus.PAID, 0, 20)).thenReturn(expected);

        OrderPage actual = service.searchOrders(new SearchOrdersCriteria("  CUST-1  ", OrderStatus.PAID, 0, 20));
        assertSame(expected, actual);
        verify(orderRepository).findAll("CUST-1", OrderStatus.PAID, 0, 20);
    }

    @Test
    @DisplayName("Should charge payment gateway, mark order PAID, and record OrderPaidEvent in outbox")
    void shouldPayOrderAndPersistOutboxEvent() {
        OrderId orderId = OrderId.generate();
        Order order = new Order(
            orderId,
            "CUST-201",
            List.of(new OrderItem(null, "PROD-1", "Gateway License", Money.of(250.00, "USD"), 1)),
            "USD"
        );
        order.pullDomainEvents();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(paymentGateway.charge(orderId, order.getTotalAmount(), "PAYPAL")).thenReturn(true);
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Order paid = service.payOrder(new PayOrderCommand(orderId, "PAYPAL"));

        assertEquals(OrderStatus.PAID, paid.getStatus());
        verify(paymentGateway).charge(orderId, order.getTotalAmount(), "PAYPAL");

        ArgumentCaptor<DomainEvent> eventCaptor = ArgumentCaptor.forClass(DomainEvent.class);
        verify(outboxRepository).save(eventCaptor.capture());
        OrderPaidEvent paidEvent = assertInstanceOf(OrderPaidEvent.class, eventCaptor.getValue());
        assertEquals("PAYPAL", paidEvent.paymentProvider());
        assertEquals(orderId.value(), paidEvent.aggregateId());
    }

    @Test
    @DisplayName("Should throw DomainException and avoid saving when payment gateway declines")
    void shouldRejectWhenPaymentDeclined() {
        OrderId orderId = OrderId.generate();
        Order order = new Order(
            orderId,
            "CUST-202",
            List.of(new OrderItem(null, "PROD-2", "Node", Money.of(50.00, "USD"), 1)),
            "USD"
        );
        order.pullDomainEvents();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(paymentGateway.charge(orderId, order.getTotalAmount(), "STRIPE")).thenReturn(false);

        assertThrows(DomainException.class, () -> service.payOrder(new PayOrderCommand(orderId, "STRIPE")));
        assertEquals(OrderStatus.PENDING, order.getStatus());
        verify(orderRepository, never()).save(any());
        verify(outboxRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should cancel order and persist OrderCancelledEvent in outbox")
    void shouldCancelOrderAndPersistOutboxEvent() {
        OrderId orderId = OrderId.generate();
        Order order = new Order(
            orderId,
            "CUST-203",
            List.of(new OrderItem(null, "PROD-3", "Sensor", Money.of(25.00, "USD"), 2)),
            "USD"
        );
        order.pullDomainEvents();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Order cancelled = service.cancelOrder(new CancelOrderCommand(orderId, "Duplicate order"));

        assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());
        ArgumentCaptor<DomainEvent> eventCaptor = ArgumentCaptor.forClass(DomainEvent.class);
        verify(outboxRepository).save(eventCaptor.capture());
        OrderCancelledEvent cancelledEvent = assertInstanceOf(OrderCancelledEvent.class, eventCaptor.getValue());
        assertEquals("Duplicate order", cancelledEvent.reason());
    }

    @Test
    @DisplayName("Should throw OrderNotFoundException when paying unknown order")
    void shouldThrowWhenOrderNotFound() {
        OrderId missingId = OrderId.generate();
        when(orderRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThrows(OrderNotFoundException.class, () -> service.payOrder(new PayOrderCommand(missingId, "STRIPE")));
        verifyNoInteractions(paymentGateway);
    }

    @Test
    @DisplayName("Should ship paid order and persist OrderShippedEvent in outbox")
    void shouldShipPaidOrderAndPersistOutboxEvent() {
        OrderId orderId = OrderId.generate();
        Order order = new Order(
            orderId,
            "CUST-204",
            List.of(new OrderItem(null, "PROD-4", "Switch", Money.of(199.00, "USD"), 1)),
            "USD"
        );
        order.markAsPaid("STRIPE");
        order.pullDomainEvents();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Order shipped = service.shipOrder(new ShipOrderCommand(orderId, "FEDEX", "FDX-7744"));

        assertEquals(OrderStatus.SHIPPED, shipped.getStatus());
        ArgumentCaptor<DomainEvent> eventCaptor = ArgumentCaptor.forClass(DomainEvent.class);
        verify(outboxRepository).save(eventCaptor.capture());
        OrderShippedEvent shippedEvent = assertInstanceOf(OrderShippedEvent.class, eventCaptor.getValue());
        assertEquals("FEDEX", shippedEvent.carrier());
        assertEquals("FDX-7744", shippedEvent.trackingNumber());
    }
}
