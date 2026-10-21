package com.davhernandezgo.cleanpatterns.application.port.in;

import com.davhernandezgo.cleanpatterns.domain.model.OrderId;

import java.math.BigDecimal;
import java.util.List;

public interface CreateOrderUseCase {

    record CreateOrderItemCommand(
        String productId,
        String productName,
        BigDecimal unitPrice,
        int quantity
    ) {}

    record CreateOrderCommand(
        String customerId,
        String currency,
        List<CreateOrderItemCommand> items
    ) {}

    OrderId createOrder(CreateOrderCommand command);
}
