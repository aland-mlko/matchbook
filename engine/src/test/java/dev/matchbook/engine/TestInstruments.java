package dev.matchbook.engine;

import dev.matchbook.engine.instrument.InstrumentRegistry;

public final class TestInstruments {
    public static final InstrumentRegistry REGISTRY = InstrumentRegistry.builder()
            .add("XYZ-USD", "XYZ", "USD", 5, 1, 0)
            .add("ABC-USD", "ABC", "USD", 1, 1, 0)
            .add("QRS-USD", "QRS", "USD", 10, 5, 0)
            .build();

    private TestInstruments() {
    }
}
