package com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web;

import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase.CreateOrderCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase.CreateOrderItemCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.GetOrderQuery;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto.CreateOrderRequest;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto.OrderResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Orders", description = "Hexagonal Architecture Order Management Endpoints")
public class OrderController {

    private final CreateOrderUseCase createOrderUseCase;
    private final GetOrderQuery getOrderQuery;

    public OrderController(CreateOrderUseCase createOrderUseCase, GetOrderQuery getOrderQuery) {
        this.createOrderUseCase = createOrderUseCase;
        this.getOrderQuery = getOrderQuery;
    }

    @PostMapping
    @Operation(summary = "Create a new Order", description = "Persists order aggregate and queues transactional outbox event")
    public ResponseEntity<Void> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        List<CreateOrderItemCommand> itemCommands = request.items().stream()
            .map(item -> new CreateOrderItemCommand(
                item.productId(),
                item.productName(),
                item.unitPrice(),
                item.quantity()
            ))
            .toList();

        CreateOrderCommand command = new CreateOrderCommand(
            request.customerId(),
            request.currency(),
            itemCommands
        );

        OrderId orderId = createOrderUseCase.createOrder(command);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(orderId.value())
            .toUri();

        return ResponseEntity.created(location).build();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get Order by ID", description = "Retrieves order aggregate details")
    public ResponseEntity<OrderResponse> getOrderById(@PathVariable("id") String id) {
        return getOrderQuery.getOrderById(OrderId.of(id))
            .map(OrderResponse::fromDomain)
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
