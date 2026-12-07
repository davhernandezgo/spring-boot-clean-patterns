package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.payment.strategy;

import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class PayPalPaymentStrategy implements PaymentStrategy {

    private static final Logger log = LoggerFactory.getLogger(PayPalPaymentStrategy.class);

    @Override
    public String getProviderName() {
        return "PAYPAL";
    }

    @Override
    public boolean executePayment(OrderId orderId, Money amount) {
        log.info("[PayPal Gateway] Capturing payment for Order {}: {} {}",
            orderId.value(), amount.amount(), amount.currency());
        return true;
    }
}
