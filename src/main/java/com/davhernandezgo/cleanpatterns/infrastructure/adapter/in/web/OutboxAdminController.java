package com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web;

import com.davhernandezgo.cleanpatterns.application.port.in.OutboxDlqUseCase;
import com.davhernandezgo.cleanpatterns.application.port.in.OutboxDlqUseCase.OutboxDlqEventView;
import com.davhernandezgo.cleanpatterns.application.port.in.OutboxDlqUseCase.OutboxHealthSnapshot;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/outbox")
@Tag(name = "Transactional Outbox DLQ", description = "Operational inspection and replay endpoints for poisoned Outbox events")
public class OutboxAdminController {

    private final OutboxDlqUseCase outboxDlqUseCase;

    public OutboxAdminController(OutboxDlqUseCase outboxDlqUseCase) {
        this.outboxDlqUseCase = outboxDlqUseCase;
    }

    @GetMapping("/dlq")
    @Operation(summary = "List Dead-Letter Outbox events", description = "Returns DEAD_LETTER events ordered oldest-first for diagnosis and replay")
    public ResponseEntity<List<OutboxDlqEventView>> listDeadLetters(
            @RequestParam(name = "limit", defaultValue = "50") int limit) {
        return ResponseEntity.ok(outboxDlqUseCase.listDeadLetterEvents(limit));
    }

    @PostMapping("/dlq/{id}/replay")
    @Operation(summary = "Replay a single Dead-Letter event", description = "Resets retry metadata and moves a DEAD_LETTER event back to PENDING")
    public ResponseEntity<OutboxDlqEventView> replayDeadLetter(@PathVariable("id") String id) {
        return ResponseEntity.ok(outboxDlqUseCase.replayDeadLetterEvent(id));
    }

    @PostMapping("/dlq/replay-all")
    @Operation(summary = "Batch replay Dead-Letter events", description = "Re-queues up to limit DEAD_LETTER events back to PENDING")
    public ResponseEntity<Map<String, Integer>> replayAllDeadLetters(
            @RequestParam(name = "limit", defaultValue = "100") int limit) {
        int replayedCount = outboxDlqUseCase.replayAllDeadLetterEvents(limit);
        return ResponseEntity.ok(Map.of("replayedCount", replayedCount));
    }

    @GetMapping("/stats")
    @Operation(summary = "Outbox queue health summary", description = "Returns counts of PENDING, PROCESSED, and DEAD_LETTER outbox events")
    public ResponseEntity<OutboxHealthSnapshot> getOutboxStats() {
        return ResponseEntity.ok(outboxDlqUseCase.getOutboxHealth());
    }
}
