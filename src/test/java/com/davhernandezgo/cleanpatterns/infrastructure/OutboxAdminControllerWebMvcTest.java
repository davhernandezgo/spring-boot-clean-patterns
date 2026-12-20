package com.davhernandezgo.cleanpatterns.infrastructure;

import com.davhernandezgo.cleanpatterns.application.port.in.OutboxDlqUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.OutboxDlqUseCase.OutboxDlqEventView;
import com.davhernandezgo.cleanpatterns.application.port.in.OutboxDlqUseCase.OutboxHealthSnapshot;
import com.davhernandezgo.cleanpatterns.domain.exception.OutboxEventNotFoundException;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.GlobalExceptionHandler;
import com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.OutboxAdminController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OutboxAdminController.class)
@Import(GlobalExceptionHandler.class)
class OutboxAdminControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OutboxDlqUseCase outboxDlqUseCase;

    @Test
    @DisplayName("GET /api/v1/outbox/dlq returns dead-letter events")
    void shouldListDeadLetters() throws Exception {
        OutboxDlqEventView view = new OutboxDlqEventView(
            "evt-9", "ORDER", "ord-9", "OrderPaidEvent", "{}", "DEAD_LETTER", 5,
            "Broker unreachable", Instant.parse("2026-12-19T10:00:00Z"), Instant.parse("2026-12-19T10:05:00Z")
        );
        when(outboxDlqUseCase.listDeadLetterEvents(50)).thenReturn(List.of(view));

        mockMvc.perform(get("/api/v1/outbox/dlq"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value("evt-9"))
            .andExpect(jsonPath("$[0].status").value("DEAD_LETTER"))
            .andExpect(jsonPath("$[0].retryCount").value(5));
    }

    @Test
    @DisplayName("POST /api/v1/outbox/dlq/{id}/replay returns 404 ProblemDetail when missing")
    void shouldReturn404WhenReplayingUnknownOutboxEvent() throws Exception {
        when(outboxDlqUseCase.replayDeadLetterEvent("missing-id"))
            .thenThrow(new OutboxEventNotFoundException("missing-id"));

        mockMvc.perform(post("/api/v1/outbox/dlq/{id}/replay", "missing-id"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.title").value("Outbox Event Not Found"));
    }

    @Test
    @DisplayName("POST /api/v1/outbox/dlq/replay-all and GET /api/v1/outbox/stats succeed")
    void shouldReplayAllAndReturnStats() throws Exception {
        when(outboxDlqUseCase.replayAllDeadLetterEvents(100)).thenReturn(3);
        when(outboxDlqUseCase.getOutboxHealth()).thenReturn(new OutboxHealthSnapshot(3, 10, 0));

        mockMvc.perform(post("/api/v1/outbox/dlq/replay-all"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.replayedCount").value(3));

        mockMvc.perform(get("/api/v1/outbox/stats"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.pendingCount").value(3))
            .andExpect(jsonPath("$.processedCount").value(10))
            .andExpect(jsonPath("$.deadLetterCount").value(0));
    }
}
