package com.davhernandezgo.cleanpatterns.application.service;

import com.davhernandezgo.cleanpatterns.application.port.in.CancelOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.GetOrderQuery;
import com.davhernandezgo.cleanpatterns.application.port.in.PayOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.ShipOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.out.OrderRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.OutboxRepositoryPort;
import com.davhernandezgo.cleanpatterns.application.port.out.PaymentGatewayPort;
import com.davhernandezgo.cleanpatterns.domain.event.DomainEvent;
import com.davhernandezgo.cleanpatterns.domain.exception.DomainException;
import com.davhernandezgo.cleanpatterns.domain.exception.OrderNotFoundException;
import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.domain.model.OrderItem;
import com.davhernandezgo.cleanpatterns.domain.model.OrderStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class OrderApplicationService implements CreateOrderUseCase, GetOrderQuery, PayOrderUseCase, CancelOrderUseCase, ShipOrderUseCase {

    private final OrderRepositoryPort orderRepository;
    private final OutboxRepositoryPort outboxRepository;
    private final PaymentGatewayPort paymentGateway;

    public OrderApplicationService(OrderRepositoryPort orderRepository,
                                   OutboxRepositoryPort outboxRepository,
                                   PaymentGatewayPort paymentGateway) {
        this.orderRepository = orderRepository;
        this.outboxRepository = outboxRepository;
        this.paymentGateway = paymentGateway;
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
        persistOutboxEvents(order);

        return orderId;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Order> getOrderById(OrderId orderId) {
        return orderRepository.findById(orderId);
    }

    @Override
    @Transactional
    public Order payOrder(PayOrderCommand command) {
        Order order = orderRepository.findById(command.orderId())
            .orElseThrow(() -> new OrderNotFoundException(command.orderId()));

        order.getStatus().validateTransitionTo(OrderStatus.PAID);

        boolean charged = paymentGateway.charge(order.getId(), order.getTotalAmount(), command.paymentProvider());
        if (!charged) {
            throw new DomainException("Payment authorization declined for order " + order.getId().value());
        }

        order.markAsPaid(command.paymentProvider());
        Order saved = orderRepository.save(order);
        persistOutboxEvents(order);
        return saved;
    }

    @Override
    @Transactional
    public Order cancelOrder(CancelOrderCommand command) {
        Order order = orderRepository.findById(command.orderId())
            .orElseThrow(() -> new OrderNotFoundException(command.orderId()));

        order.cancel(command.reason());
        Order saved = orderRepository.save(order);
        persistOutboxEvents(order);
        return saved;
    }

    @Override
    @Transactional
    public Order shipOrder(ShipOrderCommand command) {
        Order order = orderRepository.findById(command.orderId())
            .orElseThrow(() -> new OrderNotFoundException(command.orderId()));

        order.ship(command.carrier(), command.trackingNumber());
        Order saved = orderRepository.save(order);
        persistOutboxEvents(order);
        return saved;
    }

    private void persistOutboxEvents(Order order) {
        List<DomainEvent> events = order.pullDomainEvents();
        for (DomainEvent event : events) {
            outboxRepository.save(event);
        }
    }
}
