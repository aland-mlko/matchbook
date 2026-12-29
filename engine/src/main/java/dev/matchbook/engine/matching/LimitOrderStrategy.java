package dev.matchbook.engine.matching;

import dev.matchbook.engine.event.RejectReason;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.Side;
import dev.matchbook.engine.order.TimeInForce;

import java.util.Optional;

public final class LimitOrderStrategy implements OrderTypeStrategy {
    static final LimitOrderStrategy INSTANCE = new LimitOrderStrategy();

    private LimitOrderStrategy() {
    }

    @Override
    public Optional<RejectReason> validate(Order order) {
        return order.instrument().isValidPrice(order.price())
                ? Optional.empty()
                : Optional.of(RejectReason.INVALID_PRICE);
    }

    @Override
    public boolean crosses(Order taker, long makerPrice) {
        return taker.side() == Side.BUY ? makerPrice <= taker.price() : makerPrice >= taker.price();
    }

    @Override
    public Remainder onRemainder(Order order) {
        return order.timeInForce() == TimeInForce.GTC ? Remainder.REST : Remainder.CANCEL;
    }
}
