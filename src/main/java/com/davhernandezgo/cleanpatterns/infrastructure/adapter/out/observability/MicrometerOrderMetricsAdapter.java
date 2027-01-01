package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.observability;

import com.davhernandezgo.cleanpatterns.application.port.out.OrderMetricsPort;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Micrometer adapter backing {@link OrderMetricsPort} for Prometheus / Actuator scraping.
 */
@Component
public class MicrometerOrderMetricsAdapter implements OrderMetricsPort {

    private final MeterRegistry meterRegistry;

    public MicrometerOrderMetricsAdapter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void recordOrderCreated(String currency) {
        Counter.builder("cleanpatterns.orders.created")
            .description("Total number of orders created")
            .tag("currency", normalizeTag(currency, "UNKNOWN"))
            .register(meterRegistry)
            .increment();
    }

    @Override
    public void recordOrderPaid(String provider) {
        Counter.builder("cleanpatterns.orders.paid")
            .description("Total number of orders successfully paid")
            .tag("provider", normalizeTag(provider, "DEFAULT"))
            .register(meterRegistry)
            .increment();
    }

    @Override
    public void recordOrderCancelled() {
        Counter.builder("cleanpatterns.orders.cancelled")
            .description("Total number of orders cancelled")
            .register(meterRegistry)
            .increment();
    }

    @Override
    public void recordOrderShipped(String carrier) {
        Counter.builder("cleanpatterns.orders.shipped")
            .description("Total number of orders shipped")
            .tag("carrier", normalizeTag(carrier, "UNKNOWN"))
            .register(meterRegistry)
            .increment();
    }

    private static String normalizeTag(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim().toUpperCase();
    }
}
