package dev.matchbook.engine.command;

import dev.matchbook.engine.instrument.Instrument;

public sealed interface Command permits PlaceOrder, CancelOrder {
    long sequence();

    long timestamp();

    Instrument instrument();
}
