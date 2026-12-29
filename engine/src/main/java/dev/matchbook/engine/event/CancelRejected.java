package dev.matchbook.engine.event;

public record CancelRejected(EventMeta meta, long orderId, long accountId, CancelRejectReason reason)
        implements EngineEvent {
}
