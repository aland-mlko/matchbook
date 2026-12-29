package dev.matchbook.engine.matching;

import dev.matchbook.engine.order.WorkingOrder;

import java.util.List;
import java.util.Objects;

public record BookSnapshot(
        String symbol,
        List<WorkingOrder> bids,
        List<WorkingOrder> asks,
        long lastEventSequence,
        long lastTradeId) {
    public BookSnapshot {
        Objects.requireNonNull(symbol, "symbol");
        bids = List.copyOf(bids);
        asks = List.copyOf(asks);
    }
}
