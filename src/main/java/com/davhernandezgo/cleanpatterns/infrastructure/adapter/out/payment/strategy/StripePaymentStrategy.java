package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.payment.strategy;

import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class StripePaymentStrategy implements PaymentStrategy {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentStrategy.class);

    @Override
    public String getProviderName() {
        return "STRIPE";
    }

    @Override
    public boolean executePayment(OrderId orderId, Money amount) {
        log.info("[Stripe Gateway] Authorizing charge for Order {}: {} {}",
            orderId.value(), amount.amount(), amount.currency());
        return true;
    }
}
