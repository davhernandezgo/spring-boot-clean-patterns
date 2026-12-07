package com.davhernandezgo.cleanpatterns.domain.exception;

import com.davhernandezgo.cleanpatterns.domain.model.OrderId;

public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(OrderId orderId) {
        super("Order not found: " + orderId.value());
    }
}
