package dev.matchbook.engine.instrument;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class InstrumentRegistry {
    private final List<Instrument> byId;
    private final Map<String, Instrument> bySymbol;

    private InstrumentRegistry(List<Instrument> byId, Map<String, Instrument> bySymbol) {
        this.byId = List.copyOf(byId);
        this.bySymbol = Map.copyOf(bySymbol);
    }

    public static Builder builder() {
        return new Builder();
    }

    public Optional<Instrument> find(String symbol) {
        return Optional.ofNullable(bySymbol.get(symbol));
    }

    public Instrument get(String symbol) {
        Instrument instrument = bySymbol.get(symbol);
        if (instrument == null) throw new IllegalArgumentException("unknown symbol: " + symbol);
        return instrument;
    }

    public Instrument get(int id) {
        return byId.get(id);
    }

    public List<Instrument> all() {
        return byId;
    }

    public static final class Builder {
        private final List<Instrument> byId = new ArrayList<>();
        private final Map<String, Instrument> bySymbol = new HashMap<>();

        private Builder() {
        }

        public Builder add(String symbol, String baseAsset, String quoteAsset,
                           long tickSize, long lotSize, int quantityScale) {
            if (bySymbol.containsKey(symbol)) throw new IllegalArgumentException("duplicate symbol: " + symbol);
            Instrument instrument = new Instrument(byId.size(), symbol, baseAsset, quoteAsset,
                    tickSize, lotSize, quantityScale);
            byId.add(instrument);
            bySymbol.put(symbol, instrument);
            return this;
        }

        public InstrumentRegistry build() {
            return new InstrumentRegistry(byId, bySymbol);
        }
    }
}
