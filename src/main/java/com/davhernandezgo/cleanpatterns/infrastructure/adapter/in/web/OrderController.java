package com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web;

import com.davhernandezgo.cleanpatterns.application.port.in.CancelOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.CancelOrderUseCase.CancelOrderCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase.CreateOrderCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase.CreateOrderItemCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.GetOrderQuery;
import com.davhernandezgo.cleanpatterns.application.port.in.PayOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.PayOrderUseCase.PayOrderCommand;
import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery;
import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery.SearchOrdersCriteria;
import com.davhernandezgo.cleanpatterns.application.port.in.ShipOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.ShipOrderUseCase.ShipOrderCommand;
import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.domain.model.OrderStatus;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto.CancelOrderRequest;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto.CreateOrderRequest;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto.OrderResponse;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto.PagedOrderResponse;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto.PayOrderRequest;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto.ShipOrderRequest;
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
    private final SearchOrdersQuery searchOrdersQuery;
    private final PayOrderUseCase payOrderUseCase;
    private final CancelOrderUseCase cancelOrderUseCase;
    private final ShipOrderUseCase shipOrderUseCase;

    public OrderController(CreateOrderUseCase createOrderUseCase,
                           GetOrderQuery getOrderQuery,
                           SearchOrdersQuery searchOrdersQuery,
                           PayOrderUseCase payOrderUseCase,
                           CancelOrderUseCase cancelOrderUseCase,
                           ShipOrderUseCase shipOrderUseCase) {
        this.createOrderUseCase = createOrderUseCase;
        this.getOrderQuery = getOrderQuery;
        this.searchOrdersQuery = searchOrdersQuery;
        this.payOrderUseCase = payOrderUseCase;
        this.cancelOrderUseCase = cancelOrderUseCase;
        this.shipOrderUseCase = shipOrderUseCase;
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

    @GetMapping
    @Operation(summary = "Search Orders", description = "Retrieves paginated orders filtered by optional customerId and status")
    public ResponseEntity<PagedOrderResponse> searchOrders(
            @RequestParam(value = "customerId", required = false) String customerId,
            @RequestParam(value = "status", required = false) OrderStatus status,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        var orderPage = searchOrdersQuery.searchOrders(new SearchOrdersCriteria(customerId, status, page, size));
        return ResponseEntity.ok(PagedOrderResponse.fromDomain(orderPage));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get Order by ID", description = "Retrieves order aggregate details")
    public ResponseEntity<OrderResponse> getOrderById(@PathVariable("id") String id) {
        return getOrderQuery.getOrderById(OrderId.of(id))
            .map(OrderResponse::fromDomain)
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/pay")
    @Operation(summary = "Pay an Order", description = "Authorizes payment via strategy adapter and records OrderPaidEvent in outbox")
    public ResponseEntity<OrderResponse> payOrder(
            @PathVariable("id") String id,
            @RequestBody(required = false) PayOrderRequest request) {
        String provider = request != null ? request.paymentProvider() : null;
        Order paid = payOrderUseCase.payOrder(new PayOrderCommand(OrderId.of(id), provider));
        return ResponseEntity.ok(OrderResponse.fromDomain(paid));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel an Order", description = "Cancels an eligible order and records OrderCancelledEvent in outbox")
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable("id") String id,
            @RequestBody(required = false) CancelOrderRequest request) {
        String reason = request != null ? request.reason() : null;
        Order cancelled = cancelOrderUseCase.cancelOrder(new CancelOrderCommand(OrderId.of(id), reason));
        return ResponseEntity.ok(OrderResponse.fromDomain(cancelled));
    }

    @PostMapping("/{id}/ship")
    @Operation(summary = "Ship a paid Order", description = "Dispatches a paid order via carrier and records OrderShippedEvent in outbox")
    public ResponseEntity<OrderResponse> shipOrder(
            @PathVariable("id") String id,
            @Valid @RequestBody ShipOrderRequest request) {
        Order shipped = shipOrderUseCase.shipOrder(new ShipOrderCommand(OrderId.of(id), request.carrier(), request.trackingNumber()));
        return ResponseEntity.ok(OrderResponse.fromDomain(shipped));
    }
}
