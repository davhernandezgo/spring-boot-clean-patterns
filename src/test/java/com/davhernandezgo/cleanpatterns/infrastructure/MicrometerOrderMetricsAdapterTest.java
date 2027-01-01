package com.davhernandezgo.cleanpatterns.infrastructure;

import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.observability.MicrometerOrderMetricsAdapter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MicrometerOrderMetricsAdapterTest {

    @Test
    @DisplayName("Records normalized Micrometer counters for all order lifecycle transitions")
    void shouldRecordNormalizedLifecycleCounters() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerOrderMetricsAdapter adapter = new MicrometerOrderMetricsAdapter(registry);

        adapter.recordOrderCreated("usd");
        adapter.recordOrderCreated("  ");
        adapter.recordOrderPaid("stripe");
        adapter.recordOrderCancelled();
        adapter.recordOrderShipped("dhl");

        assertEquals(1.0, registry.get("cleanpatterns.orders.created").tag("currency", "USD").counter().count());
        assertEquals(1.0, registry.get("cleanpatterns.orders.created").tag("currency", "UNKNOWN").counter().count());
        assertEquals(1.0, registry.get("cleanpatterns.orders.paid").tag("provider", "STRIPE").counter().count());
        assertEquals(1.0, registry.get("cleanpatterns.orders.cancelled").counter().count());
        assertEquals(1.0, registry.get("cleanpatterns.orders.shipped").tag("carrier", "DHL").counter().count());
    }
}
