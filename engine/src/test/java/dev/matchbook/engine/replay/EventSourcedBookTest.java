package dev.matchbook.engine.replay;

import dev.matchbook.engine.command.CancelOrder;
import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.command.PlaceOrder;
import dev.matchbook.engine.event.EngineEvent;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.matching.MakerTakerFeeSchedule;
import dev.matchbook.engine.matching.OrderBook;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.Side;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static dev.matchbook.engine.TestInstruments.REGISTRY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventSourcedBookTest {
    private static final Instrument XYZ = REGISTRY.get("XYZ-USD");

    private final OrderBook engineBook = new OrderBook(XYZ, MakerTakerFeeSchedule.free());
    private final List<EngineEvent> events = new ArrayList<>();

    private void run(Command... commands) {
        for (Command command : commands) events.addAll(engineBook.apply(command));
    }

    @Test
    void rebuilds_resting_orders_partial_fills_and_cancels_from_events_alone() {
        run(new PlaceOrder(1, Order.limit(1, 1, XYZ, Side.SELL, 100, 10, 0)),
                new PlaceOrder(2, Order.limit(2, 1, XYZ, Side.SELL, 105, 10, 0)),
                new PlaceOrder(3, Order.limit(3, 2, XYZ, Side.BUY, 100, 4, 0)),
                new PlaceOrder(4, Order.limit(4, 2, XYZ, Side.BUY, 95, 7, 0)),
                new PlaceOrder(5, Order.market(5, 3, XYZ, Side.BUY, 100, 0)),
                new CancelOrder(6, 0, XYZ, 4, 2),
                new PlaceOrder(7, Order.limit(6, 3, XYZ, Side.BUY, 90, 2, 0)));

        EventSourcedBook rebuilt = new EventSourcedBook("XYZ-USD");
        rebuilt.applyAll(events);

        assertThat(rebuilt.snapshot()).isEqualTo(engineBook.snapshot());
    }

    @Test
    void a_missing_event_is_detected() {
        run(new PlaceOrder(1, Order.limit(1, 1, XYZ, Side.SELL, 100, 10, 0)),
                new PlaceOrder(2, Order.limit(2, 1, XYZ, Side.SELL, 105, 10, 0)));

        EventSourcedBook rebuilt = new EventSourcedBook("XYZ-USD");

        assertThatThrownBy(() -> rebuilt.apply(events.get(1)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("gap");
    }

    @Test
    void events_for_another_symbol_are_refused() {
        run(new PlaceOrder(1, Order.limit(1, 1, XYZ, Side.SELL, 100, 10, 0)));

        assertThatThrownBy(() -> new EventSourcedBook("ABC-USD").apply(events.getFirst()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
