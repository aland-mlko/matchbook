package dev.matchbook.engine.matching;

import dev.matchbook.engine.event.RejectReason;
import dev.matchbook.engine.order.Order;

import java.util.Optional;

public final class MarketOrderStrategy implements OrderTypeStrategy {
    static final MarketOrderStrategy INSTANCE = new MarketOrderStrategy();

    private MarketOrderStrategy() {
    }

    @Override
    public Optional<RejectReason> validate(Order order) {
        return order.price() == 0 ? Optional.empty() : Optional.of(RejectReason.INVALID_PRICE);
    }

    @Override
    public boolean crosses(Order taker, long makerPrice) {
        return true;
    }

    @Override
    public Remainder onRemainder(Order order) {
        return Remainder.CANCEL;
    }
}
