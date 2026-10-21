package com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto;

import com.davhernandezgo.cleanpatterns.domain.model.Order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
    String id,
    String customerId,
    String status,
    BigDecimal totalAmount,
    String currency,
    Instant createdAt,
    List<ItemResponse> items
) {
    public record ItemResponse(
        String id,
        String productId,
        String productName,
        BigDecimal unitPrice,
        int quantity,
        BigDecimal subtotal
    ) {}

    public static OrderResponse fromDomain(Order order) {
        List<ItemResponse> itemResponses = order.getItems().stream()
            .map(item -> new ItemResponse(
                item.getId(),
                item.getProductId(),
                item.getProductName(),
                item.getUnitPrice().amount(),
                item.getQuantity(),
                item.calculateSubtotal().amount()
            ))
            .toList();

        return new OrderResponse(
            order.getId().value(),
            order.getCustomerId(),
            order.getStatus().name(),
            order.getTotalAmount().amount(),
            order.getTotalAmount().currency(),
            order.getCreatedAt(),
            itemResponses
        );
    }
}
