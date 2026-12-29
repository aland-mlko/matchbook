package dev.matchbook.engine.sequencer;

import java.util.Objects;

public record CancelRequest(long accountId, String symbol, long orderId) {
    public CancelRequest {
        Objects.requireNonNull(symbol, "symbol");
    }
}
