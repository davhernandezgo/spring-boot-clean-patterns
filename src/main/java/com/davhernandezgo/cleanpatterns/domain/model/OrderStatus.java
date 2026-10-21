package com.davhernandezgo.cleanpatterns.domain.model;

import com.davhernandezgo.cleanpatterns.domain.exception.DomainException;

public enum OrderStatus {
    PENDING,
    PAID,
    CANCELLED,
    SHIPPED;

    public void validateTransitionTo(OrderStatus newStatus) {
        boolean valid = switch (this) {
            case PENDING -> newStatus == PAID || newStatus == CANCELLED;
            case PAID -> newStatus == SHIPPED || newStatus == CANCELLED;
            case CANCELLED, SHIPPED -> false;
        };

        if (!valid) {
            throw new DomainException("Illegal order status transition from " + this + " to " + newStatus);
        }
    }
}
