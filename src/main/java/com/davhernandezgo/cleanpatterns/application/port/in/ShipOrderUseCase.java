package com.davhernandezgo.cleanpatterns.application.port.in;

import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;

public interface ShipOrderUseCase {

    Order shipOrder(ShipOrderCommand command);

    record ShipOrderCommand(
        OrderId orderId,
        String carrier,
        String trackingNumber
    ) {}
}
