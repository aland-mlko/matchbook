package dev.matchbook.engine.event;

import dev.matchbook.engine.order.Order;

public record OrderAccepted(EventMeta meta, Order order) implements EngineEvent {
}
