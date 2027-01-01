package com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto;

import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery.OrderPage;

import java.util.List;

public record PagedOrderResponse(
    List<OrderResponse> items,
    int page,
    int size,
    long totalElements,
    int totalPages
) {
    public static PagedOrderResponse fromDomain(OrderPage orderPage) {
        List<OrderResponse> responses = orderPage.items().stream()
            .map(OrderResponse::fromDomain)
            .toList();
        return new PagedOrderResponse(
            responses,
            orderPage.page(),
            orderPage.size(),
            orderPage.totalElements(),
            orderPage.totalPages()
        );
    }
}
