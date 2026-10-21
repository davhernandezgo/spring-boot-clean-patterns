package com.davhernandezgo.cleanpatterns.application.port.in;

import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;

import java.util.Optional;

public interface GetOrderQuery {
    Optional<Order> getOrderById(OrderId orderId);
}
