package dev.matchbook.engine.event;

public sealed interface EngineEvent
        permits OrderAccepted, OrderRejected, TradeExecuted, OrderCancelled, CancelRejected {
    EventMeta meta();
}
