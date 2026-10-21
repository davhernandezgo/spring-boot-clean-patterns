package com.davhernandezgo.cleanpatterns.application.service;

import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.GetOrderQuery;
import com.davhernandezgo.cleanpatterns.application.port.out.OrderRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort;
import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;
import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.domain.model.OrderItem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class OrderApplicationService implements CreateOrderUseCase, GetOrderQuery {

    private final OrderRepositoryPort orderRepository;
    private final OutboxRepositoryPort outboxRepository;

    public OrderApplicationService(OrderRepositoryPort orderRepository, OutboxRepositoryPort outboxRepository) {
        this.orderRepository = orderRepository;
        this.outboxRepository = outboxRepository;
    }

    @Override
    @Transactional
    public OrderId createOrder(CreateOrderCommand command) {
        List<OrderItem> items = command.items().stream()
            .map(itemCmd -> new OrderItem(
                null,
                itemCmd.productId(),
                itemCmd.productName(),
                new Money(itemCmd.unitPrice(), command.currency()),
                itemCmd.quantity()
            ))
            .toList();

        OrderId orderId = OrderId.generate();
        Order order = new Order(orderId, command.customerId(), items, command.currency());

        // 1. Persist Domain Entity
        orderRepository.save(order);

        // 2. Transactional Outbox: persist all domain events within the same DB transaction
        List<DomainEvent> events = order.pullDomainEvents();
        for (DomainEvent event : events) {
            outboxRepository.save(event);
        }

        return orderId;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Order> getOrderById(OrderId orderId) {
        return orderRepository.findById(orderId);
    }
}
