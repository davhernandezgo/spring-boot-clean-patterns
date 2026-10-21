package com.davhernandezgo.cleanpatterns.domain.model;

import java.util.Objects;
import java.util.UUID;

public record OrderId(String value) {
    public OrderId {
        Objects.requireNonNull(value, "OrderId value cannot be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("OrderId cannot be blank");
        }
    }

    public static OrderId generate() {
        return new OrderId(UUID.randomUUID().toString());
    }

    public static OrderId of(String value) {
        return new OrderId(value);
    }
}
