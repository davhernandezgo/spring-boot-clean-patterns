package com.davhernandezgo.cleanpatterns.application.port.out;

import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery.OrderPage;
import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.domain.model.OrderStatus;

import java.util.Optional;

public interface OrderRepositoryPort {
    Order save(Order order);
    Optional<Order> findById(OrderId id);
    OrderPage findAll(String customerId, OrderStatus status, int page, int size);
}
