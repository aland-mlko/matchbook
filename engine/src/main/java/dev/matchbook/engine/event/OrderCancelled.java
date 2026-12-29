package dev.matchbook.engine.event;

public record OrderCancelled(EventMeta meta, long orderId, long accountId,
                             long cancelledQuantity, CancelReason reason) implements EngineEvent {
}
