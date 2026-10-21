package com.davhernandezgo.cleanpatterns.application;

import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase.CreateOrderCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase.CreateOrderItemCommand;
import com.davhernandezgo.cleanpatterns.application.port.out.OrderRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.service.OrderApplicationService;
import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;
import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderApplicationServiceTest {

    @Mock
    private OrderRepositoryPort orderRepository;

    @Mock
    private OutboxRepositoryPort outboxRepository;

    private OrderApplicationService service;

    @BeforeEach
    void setUp() {
        service = new OrderApplicationService(orderRepository, outboxRepository);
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
    }
}
