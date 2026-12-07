package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.payment;

import com.davhernandezgo.cleanpatterns.application.port.out.PaymentGatewayPort;
import com.davhernandezgo.cleanpatterns.domain.exception.DomainException;
import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.payment.strategy.PaymentStrategy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class PaymentGatewayAdapter implements PaymentGatewayPort {

    private final Map<String, PaymentStrategy> strategies;
    private final String defaultProvider;

    public PaymentGatewayAdapter(List<PaymentStrategy> strategyList,
                                 @Value("${payment.default-provider:STRIPE}") String defaultProvider) {
        this.strategies = strategyList.stream()
            .collect(Collectors.toMap(s -> s.getProviderName().toUpperCase(Locale.ROOT), Function.identity()));
        this.defaultProvider = defaultProvider.toUpperCase(Locale.ROOT);
    }

    @Override
    public boolean charge(OrderId orderId, Money amount) {
        return charge(orderId, amount, defaultProvider);
    }

    @Override
    public boolean charge(OrderId orderId, Money amount, String provider) {
        String resolved = (provider == null || provider.isBlank())
            ? defaultProvider
            : provider.trim().toUpperCase(Locale.ROOT);
        PaymentStrategy strategy = strategies.get(resolved);
        if (strategy == null) {
            throw new DomainException("Unsupported payment provider: " + resolved);
        }
        return strategy.executePayment(orderId, amount);
    }
}
