package com.davhernandezgo.cleanpatterns.application.port.out;

/**
 * Outbound port for recording domain lifecycle telemetry without coupling
 * the application core to a concrete metrics SDK.
 */
public interface OrderMetricsPort {

    OrderMetricsPort NOOP = new OrderMetricsPort() {
        @Override
        public void recordOrderCreated(String currency) {}

        @Override
        public void recordOrderPaid(String provider) {}

        @Override
        public void recordOrderCancelled() {}

        @Override
        public void recordOrderShipped(String carrier) {}
    };

    void recordOrderCreated(String currency);

    void recordOrderPaid(String provider);

    void recordOrderCancelled();

    void recordOrderShipped(String carrier);
}
