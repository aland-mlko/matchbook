package dev.matchbook.engine.sequencer;

import dev.matchbook.engine.order.OrderType;
import dev.matchbook.engine.order.Side;
import dev.matchbook.engine.order.TimeInForce;

import java.util.Objects;

public record OrderRequest(
        long accountId,
        String symbol,
        Side side,
        OrderType type,
        TimeInForce timeInForce,
        long price,
        long quantity) {
    public OrderRequest {
        Objects.requireNonNull(symbol, "symbol");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(timeInForce, "timeInForce");
    }

    public static OrderRequest limit(long accountId, String symbol, Side side, long price, long quantity) {
        return new OrderRequest(accountId, symbol, side, OrderType.LIMIT, TimeInForce.GTC, price, quantity);
    }

    public static OrderRequest market(long accountId, String symbol, Side side, long quantity) {
        return new OrderRequest(accountId, symbol, side, OrderType.MARKET, TimeInForce.IOC, 0, quantity);
    }
}
