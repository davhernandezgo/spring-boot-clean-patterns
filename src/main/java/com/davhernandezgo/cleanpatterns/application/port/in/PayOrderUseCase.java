package com.davhernandezgo.cleanpatterns.application.port.in;

import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;

import java.util.Objects;

public interface PayOrderUseCase {

    Order payOrder(PayOrderCommand command);

    record PayOrderCommand(OrderId orderId, String paymentProvider) {
        public PayOrderCommand {
            Objects.requireNonNull(orderId, "OrderId is required");
        }
    }
}
