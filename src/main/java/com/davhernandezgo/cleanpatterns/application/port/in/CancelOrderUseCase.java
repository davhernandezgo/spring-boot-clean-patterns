package com.davhernandezgo.cleanpatterns.application.port.in;

import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;

import java.util.Objects;

public interface CancelOrderUseCase {

    Order cancelOrder(CancelOrderCommand command);

    record CancelOrderCommand(OrderId orderId, String reason) {
        public CancelOrderCommand {
            Objects.requireNonNull(orderId, "OrderId is required");
        }
    }
}
