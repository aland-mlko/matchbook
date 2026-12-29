package dev.matchbook.engine.matching;

import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.instrument.InstrumentRegistry;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.OrderType;
import dev.matchbook.engine.order.TimeInForce;
import org.junit.jupiter.api.Test;

import static dev.matchbook.engine.order.Side.BUY;
import static dev.matchbook.engine.order.Side.SELL;
import static org.assertj.core.api.Assertions.assertThat;

class OrderTypeStrategyTest {
    private static final Instrument XYZ = InstrumentRegistry.builder()
            .add("XYZ-USD", "XYZ", "USD", 1, 1, 0).build().get("XYZ-USD");

    private final OrderTypeStrategy limit = OrderTypeStrategy.of(OrderType.LIMIT);
    private final OrderTypeStrategy market = OrderTypeStrategy.of(OrderType.MARKET);

    @Test
    void a_limit_buy_crosses_asks_at_or_below_its_price() {
        Order buy = Order.limit(1, 1, XYZ, BUY, 100, 1, 0);
        assertThat(limit.crosses(buy, 99)).isTrue();
        assertThat(limit.crosses(buy, 100)).isTrue();
        assertThat(limit.crosses(buy, 101)).isFalse();
    }

    @Test
    void a_limit_sell_crosses_bids_at_or_above_its_price() {
        Order sell = Order.limit(1, 1, XYZ, SELL, 100, 1, 0);
        assertThat(limit.crosses(sell, 101)).isTrue();
        assertThat(limit.crosses(sell, 100)).isTrue();
        assertThat(limit.crosses(sell, 99)).isFalse();
    }

    @Test
    void a_limit_remainder_rests_for_gtc_and_cancels_for_ioc() {
        Order gtc = Order.limit(1, 1, XYZ, BUY, 100, 1, 0);
        assertThat(limit.onRemainder(gtc)).isEqualTo(Remainder.REST);
        assertThat(limit.onRemainder(gtc.withTimeInForce(TimeInForce.IOC))).isEqualTo(Remainder.CANCEL);
    }

    @Test
    void a_market_order_crosses_any_price_and_never_rests() {
        Order buy = Order.market(1, 1, XYZ, BUY, 1, 0);
        assertThat(market.crosses(buy, Long.MAX_VALUE)).isTrue();
        assertThat(market.onRemainder(buy)).isEqualTo(Remainder.CANCEL);
        assertThat(market.onRemainder(buy.withTimeInForce(TimeInForce.GTC))).isEqualTo(Remainder.CANCEL);
    }

    @Test
    void strategies_are_shared_stateless_instances() {
        assertThat(OrderTypeStrategy.of(OrderType.LIMIT)).isSameAs(limit);
    }
}
