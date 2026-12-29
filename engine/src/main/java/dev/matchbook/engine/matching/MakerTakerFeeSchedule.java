package dev.matchbook.engine.matching;

import dev.matchbook.engine.instrument.Instrument;

public record MakerTakerFeeSchedule(long makerBps, long takerBps) implements FeeSchedule {
    private static final long BPS_PER_UNIT = 10_000;

    public MakerTakerFeeSchedule {
        if (makerBps < 0 || makerBps > BPS_PER_UNIT) throw new IllegalArgumentException("makerBps must be 0..10000");
        if (takerBps < 0 || takerBps > BPS_PER_UNIT) throw new IllegalArgumentException("takerBps must be 0..10000");
    }

    public static MakerTakerFeeSchedule free() {
        return new MakerTakerFeeSchedule(0, 0);
    }

    @Override
    public long fee(Instrument instrument, long price, long quantity, LiquidityRole role) {
        long bps = role == LiquidityRole.MAKER ? makerBps : takerBps;
        if (bps == 0) return 0;
        long scaled = Math.multiplyExact(Math.multiplyExact(price, quantity), bps);
        return Math.ceilDiv(scaled, Math.multiplyExact(instrument.quantityUnit(), BPS_PER_UNIT));
    }
}
