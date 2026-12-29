package dev.matchbook.engine.matching;

import dev.matchbook.engine.event.EngineEvent;
import dev.matchbook.engine.event.TradeExecuted;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.instrument.InstrumentRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.matchbook.engine.matching.LiquidityRole.MAKER;
import static dev.matchbook.engine.matching.LiquidityRole.TAKER;
import static dev.matchbook.engine.order.Side.BUY;
import static dev.matchbook.engine.order.Side.SELL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MakerTakerFeeScheduleTest {
    private static final Instrument BTC = InstrumentRegistry.builder()
            .add("BTC-USD", "BTC", "USD", 1, 1, 4).build().get("BTC-USD");

    private final MakerTakerFeeSchedule fees = new MakerTakerFeeSchedule(10, 25);

    @Test
    void charges_basis_points_of_notional_by_role() {
        assertThat(fees.fee(BTC, 5_000_000, 10_000, MAKER)).isEqualTo(5_000);
        assertThat(fees.fee(BTC, 5_000_000, 10_000, TAKER)).isEqualTo(12_500);
    }

    @Test
    void rounds_up_to_the_next_minor_unit() {
        assertThat(fees.fee(BTC, 101, 1, TAKER)).isEqualTo(1);
    }

    @Test
    void a_zero_rate_charges_nothing() {
        assertThat(MakerTakerFeeSchedule.free().fee(BTC, 5_000_000, 10_000, TAKER)).isZero();
    }

    @Test
    void rates_outside_0_to_100_percent_are_rejected() {
        assertThatThrownBy(() -> new MakerTakerFeeSchedule(-1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MakerTakerFeeSchedule(0, 10_001)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void overflow_is_an_error() {
        assertThatThrownBy(() -> fees.fee(BTC, Long.MAX_VALUE / 2, 10, TAKER)).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void the_book_charges_maker_and_taker_fees_on_each_fill() {
        BookFixture f = new BookFixture((instrument, price, quantity, role) -> role == MAKER ? 1 : 2);
        f.limit(1, SELL, 100, 5);
        List<EngineEvent> events = f.limit(2, BUY, 100, 5);

        assertThat(events).filteredOn(TradeExecuted.class::isInstance).singleElement()
                .isInstanceOfSatisfying(TradeExecuted.class, t -> {
                    assertThat(t.maker().fee()).isEqualTo(1);
                    assertThat(t.taker().fee()).isEqualTo(2);
                });
    }
}
