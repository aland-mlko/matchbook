package dev.matchbook.engine.matching;

import dev.matchbook.engine.instrument.Instrument;

@FunctionalInterface
public interface FeeSchedule {
    long fee(Instrument instrument, long price, long quantity, LiquidityRole role);
}
