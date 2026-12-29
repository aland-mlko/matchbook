package dev.matchbook.engine.event;

import java.util.Objects;

public record EventMeta(String symbol, long sequence, long commandSequence, long timestamp) {
    public EventMeta {
        Objects.requireNonNull(symbol, "symbol");
    }
}
