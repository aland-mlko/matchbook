package dev.matchbook.engine.command;

import dev.matchbook.engine.instrument.Instrument;

import java.util.Objects;

public record CancelOrder(long sequence, long timestamp, Instrument instrument,
                          long orderId, long accountId) implements Command {
    public CancelOrder {
        Objects.requireNonNull(instrument, "instrument");
    }
}
