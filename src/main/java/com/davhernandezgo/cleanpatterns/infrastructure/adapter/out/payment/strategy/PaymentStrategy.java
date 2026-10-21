package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.payment.strategy;

import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;

public interface PaymentStrategy {
    String getProviderName();
    boolean executePayment(OrderId orderId, Money amount);
}
