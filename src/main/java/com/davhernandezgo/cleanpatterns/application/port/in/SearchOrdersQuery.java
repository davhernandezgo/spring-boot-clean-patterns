package com.davhernandezgo.cleanpatterns.application.port.in;

import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderStatus;

import java.util.List;

/**
 * Inbound CQRS query port for paginated, filtered order retrieval.
 */
public interface SearchOrdersQuery {

    OrderPage searchOrders(SearchOrdersCriteria criteria);

    record SearchOrdersCriteria(
        String customerId,
        OrderStatus status,
        int page,
        int size
    ) {}

    record OrderPage(
        List<Order> items,
        int page,
        int size,
        long totalElements,
        int totalPages
    ) {}
}
