package dev.matchbook.engine.event;

public record OrderRejected(EventMeta meta, long orderId, long accountId, RejectReason reason)
        implements EngineEvent {
}
