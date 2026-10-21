package com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public record CreateOrderRequest(
    @NotBlank(message = "customerId cannot be blank")
    String customerId,

    @NotBlank(message = "currency is required (e.g. USD, EUR)")
    String currency,

    @NotEmpty(message = "Order must contain at least one item")
    @Valid
    List<ItemRequest> items
) {
    public record ItemRequest(
        @NotBlank(message = "productId cannot be blank")
        String productId,

        @NotBlank(message = "productName cannot be blank")
        String productName,

        @NotNull(message = "unitPrice is required")
        @DecimalMin(value = "0.01", message = "unitPrice must be greater than 0")
        BigDecimal unitPrice,

        int quantity
    ) {}
}
