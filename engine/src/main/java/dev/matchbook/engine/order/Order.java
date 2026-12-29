package dev.matchbook.engine.order;

import dev.matchbook.engine.instrument.Instrument;

import java.util.Objects;

public record Order(
        long orderId,
        long accountId,
        Instrument instrument,
        Side side,
        OrderType type,
        TimeInForce timeInForce,
        long price,
        long quantity,
        long timestamp) {
    public Order {
        Objects.requireNonNull(instrument, "instrument");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(timeInForce, "timeInForce");
    }

    public static Order limit(long orderId, long accountId, Instrument instrument, Side side,
                              long price, long quantity, long timestamp) {
        return new Order(orderId, accountId, instrument, side, OrderType.LIMIT, TimeInForce.GTC,
                price, quantity, timestamp);
    }

    public static Order market(long orderId, long accountId, Instrument instrument, Side side,
                               long quantity, long timestamp) {
        return new Order(orderId, accountId, instrument, side, OrderType.MARKET, TimeInForce.IOC,
                0, quantity, timestamp);
    }

    public Order withTimeInForce(TimeInForce tif) {
        return new Order(orderId, accountId, instrument, side, type, tif, price, quantity, timestamp);
    }
}
