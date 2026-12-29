package dev.matchbook.engine.instrument;

import java.util.Objects;

public record Instrument(
        int id,
        String symbol,
        String baseAsset,
        String quoteAsset,
        long tickSize,
        long lotSize,
        int quantityScale) {
    private static final long[] POWERS_OF_TEN = {
            1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L, 10_000_000L, 100_000_000L,
            1_000_000_000L, 10_000_000_000L, 100_000_000_000L, 1_000_000_000_000L,
            10_000_000_000_000L, 100_000_000_000_000L, 1_000_000_000_000_000L,
            10_000_000_000_000_000L, 100_000_000_000_000_000L, 1_000_000_000_000_000_000L
    };

    public Instrument {
        Objects.requireNonNull(symbol, "symbol");
        Objects.requireNonNull(baseAsset, "baseAsset");
        Objects.requireNonNull(quoteAsset, "quoteAsset");
        if (id < 0) throw new IllegalArgumentException("id must be >= 0");
        if (symbol.isBlank()) throw new IllegalArgumentException("symbol must not be blank");
        if (tickSize <= 0) throw new IllegalArgumentException("tickSize must be > 0");
        if (lotSize <= 0) throw new IllegalArgumentException("lotSize must be > 0");
        if (quantityScale < 0 || quantityScale >= POWERS_OF_TEN.length) {
            throw new IllegalArgumentException("quantityScale must be 0.." + (POWERS_OF_TEN.length - 1));
        }
    }

    public boolean isValidPrice(long price) {
        return price > 0 && price % tickSize == 0;
    }

    public boolean isValidQuantity(long quantity) {
        return quantity > 0 && quantity % lotSize == 0;
    }

    public long quantityUnit() {
        return POWERS_OF_TEN[quantityScale];
    }

    public long notional(long price, long quantity) {
        return Math.multiplyExact(price, quantity) / quantityUnit();
    }

    @Override
    public String toString() {
        return symbol;
    }
}
