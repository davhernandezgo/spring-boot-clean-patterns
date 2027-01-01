package com.davhernandezgo.cleanpatterns.infrastructure;

import com.davhernandezgo.cleanpatterns.application.port.in.CancelOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.CreateOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.GetOrderQuery;
import com.davhernandezgo.cleanpatterns.application.port.in.PayOrderUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery;
import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery.OrderPage;
import com.davhernandezgo.cleanpatterns.application.port.in.SearchOrdersQuery.SearchOrdersCriteria;
import com.davhernandezgo.cleanpatterns.application.port.in.ShipOrderUseCase;
import com.davhernandezgo.cleanpatterns.domain.exception.OrderNotFoundException;
import com.davhernandezgo.cleanpatterns.domain.model.Money;
import com.davhernandezgo.cleanpatterns.domain.model.Order;
import com.davhernandezgo.cleanpatterns.domain.model.OrderId;
import com.davhernandezgo.cleanpatterns.domain.model.OrderItem;
import com.davhernandezgo.cleanpatterns.domain.model.OrderStatus;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.GlobalExceptionHandler;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.OrderController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderController.class)
@Import(GlobalExceptionHandler.class)
class OrderControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CreateOrderUseCase createOrderUseCase;

    @MockBean
    private GetOrderQuery getOrderQuery;

    @MockBean
    private SearchOrdersQuery searchOrdersQuery;

    @MockBean
    private PayOrderUseCase payOrderUseCase;

    @MockBean
    private CancelOrderUseCase cancelOrderUseCase;

    @MockBean
    private ShipOrderUseCase shipOrderUseCase;

    @Test
    @DisplayName("POST /api/v1/orders/{id}/pay returns 200 and PAID status")
    void shouldPayOrder() throws Exception {
        OrderId id = OrderId.generate();
        Order order = new Order(
            id,
            "CUST-10",
            List.of(new OrderItem(null, "P1", "API Gateway", Money.of(49.00, "USD"), 1)),
            "USD"
        );
        order.markAsPaid("PAYPAL");

        when(payOrderUseCase.payOrder(any())).thenReturn(order);

        mockMvc.perform(post("/api/v1/orders/{id}/pay", id.value())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"paymentProvider": "PAYPAL"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(id.value()))
            .andExpect(jsonPath("$.status").value("PAID"));
    }

    @Test
    @DisplayName("POST /api/v1/orders/{id}/cancel returns RFC 7807 404 ProblemDetail when missing")
    void shouldReturnProblemDetailWhenOrderMissing() throws Exception {
        OrderId missing = OrderId.generate();
        when(cancelOrderUseCase.cancelOrder(any())).thenThrow(new OrderNotFoundException(missing));

        mockMvc.perform(post("/api/v1/orders/{id}/cancel", missing.value())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"reason": "Changed mind"}
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.title").value("Order Not Found"));
    }

    @Test
    @DisplayName("POST /api/v1/orders/{id}/ship returns 200 and SHIPPED status")
    void shouldShipOrder() throws Exception {
        OrderId id = OrderId.generate();
        Order order = new Order(
            id,
            "CUST-10",
            List.of(new OrderItem(null, "P1", "API Gateway", Money.of(49.00, "USD"), 1)),
            "USD"
        );
        order.markAsPaid("STRIPE");
        order.ship("FEDEX", "FDX-12345");

        when(shipOrderUseCase.shipOrder(any())).thenReturn(order);

        mockMvc.perform(post("/api/v1/orders/{id}/ship", id.value())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"carrier": "FEDEX", "trackingNumber": "FDX-12345"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(id.value()))
            .andExpect(jsonPath("$.status").value("SHIPPED"));
    }

    @Test
    @DisplayName("POST /api/v1/orders/{id}/pay returns RFC 7807 409 Conflict on optimistic locking failure")
    void shouldReturnConflictOnOptimisticLockingFailure() throws Exception {
        OrderId id = OrderId.generate();
        when(payOrderUseCase.payOrder(any()))
            .thenThrow(new ObjectOptimisticLockingFailureException("OrderJpaEntity", id.value()));

        mockMvc.perform(post("/api/v1/orders/{id}/pay", id.value())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"paymentProvider": "STRIPE"}
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.title").value("Optimistic Locking Conflict"));
    }

    @Test
    @DisplayName("GET /api/v1/orders returns paginated filtered orders")
    void shouldSearchOrders() throws Exception {
        OrderId id = OrderId.generate();
        Order order = new Order(
            id,
            "CUST-77",
            List.of(new OrderItem(null, "P9", "Broker", Money.of(80.00, "USD"), 2)),
            "USD"
        );
        order.markAsPaid("STRIPE");

        when(searchOrdersQuery.searchOrders(new SearchOrdersCriteria("CUST-77", OrderStatus.PAID, 0, 10)))
            .thenReturn(new OrderPage(List.of(order), 0, 10, 1L, 1));

        mockMvc.perform(get("/api/v1/orders")
                .param("customerId", "CUST-77")
                .param("status", "PAID")
                .param("page", "0")
                .param("size", "10"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.items[0].id").value(id.value()))
            .andExpect(jsonPath("$.items[0].status").value("PAID"));
    }

    @Test
    @DisplayName("GET /api/v1/orders returns RFC 7807 400 ProblemDetail on invalid status enum")
    void shouldReturnBadRequestOnInvalidStatusParam() throws Exception {
        mockMvc.perform(get("/api/v1/orders").param("status", "NOT_A_STATUS"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.title").value("Invalid Query Parameter"));
    }
}
