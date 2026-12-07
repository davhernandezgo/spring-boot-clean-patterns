package com.davhernandezgo.cleanpatterns.application.port.out;

import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;

public interface PaymentGatewayPort {
    boolean charge(OrderId orderId, Money amount);

    default boolean charge(OrderId orderId, Money amount, String provider) {
        return charge(orderId, amount);
    }
}
