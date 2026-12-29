package dev.matchbook.engine.matching;

import dev.matchbook.engine.event.RejectReason;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.OrderType;

import java.util.Optional;

public sealed interface OrderTypeStrategy permits LimitOrderStrategy, MarketOrderStrategy {
    static OrderTypeStrategy of(OrderType type) {
        return switch (type) {
            case LIMIT -> LimitOrderStrategy.INSTANCE;
            case MARKET -> MarketOrderStrategy.INSTANCE;
        };
    }

    Optional<RejectReason> validate(Order order);

    boolean crosses(Order taker, long makerPrice);

    Remainder onRemainder(Order order);
}
