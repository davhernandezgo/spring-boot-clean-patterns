package com.davhernandezgo.cleanpatterns.infrastructure;

import com.davhernandezgo.cleanpatterns.domain.exception.DomainException;
import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.payment.PaymentGatewayAdapter;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.payment.strategy.PayPalPaymentStrategy;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.payment.strategy.StripePaymentStrategy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PaymentGatewayAdapterTest {

    private final PaymentGatewayAdapter adapter = new PaymentGatewayAdapter(
        List.of(new StripePaymentStrategy(), new PayPalPaymentStrategy()),
        "STRIPE"
    );

    @Test
    @DisplayName("Should dispatch default and explicit payment strategies")
    void shouldDispatchStrategies() {
        OrderId orderId = OrderId.generate();
        Money amount = Money.of(99.95, "USD");

        assertTrue(adapter.charge(orderId, amount));
        assertTrue(adapter.charge(orderId, amount, "paypal"));
        assertTrue(adapter.charge(orderId, amount, "STRIPE"));
    }

    @Test
    @DisplayName("Should reject unsupported payment provider")
    void shouldRejectUnsupportedProvider() {
        OrderId orderId = OrderId.generate();
        Money amount = Money.of(10.00, "USD");

        assertThrows(DomainException.class, () -> adapter.charge(orderId, amount, "CRYPTO"));
    }
}
