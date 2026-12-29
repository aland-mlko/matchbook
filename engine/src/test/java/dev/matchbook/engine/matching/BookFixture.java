package dev.matchbook.engine.matching;

import dev.matchbook.engine.command.CancelOrder;
import dev.matchbook.engine.command.PlaceOrder;
import dev.matchbook.engine.event.EngineEvent;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.instrument.InstrumentRegistry;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.OrderType;
import dev.matchbook.engine.order.Side;
import dev.matchbook.engine.order.TimeInForce;

import java.util.List;

final class BookFixture {
    static final InstrumentRegistry REGISTRY = InstrumentRegistry.builder()

            .add("XYZ-USD", "XYZ", "USD", 5, 1, 0)
            .add("ABC-USD", "ABC", "USD", 1, 1, 0)
            .build();
    static final Instrument XYZ = REGISTRY.get("XYZ-USD");
    static final Instrument ABC = REGISTRY.get("ABC-USD");

    final OrderBook book;
    private long sequence;
    private long nextOrderId = 1;

    BookFixture() {
        this(MakerTakerFeeSchedule.free());
    }

    BookFixture(FeeSchedule fees) {
        this.book = new OrderBook(XYZ, fees);
    }

    long lastOrderId() {
        return nextOrderId - 1;
    }

    List<EngineEvent> limit(long account, Side side, long price, long quantity) {
        return place(new Order(nextOrderId++, account, XYZ, side, OrderType.LIMIT, TimeInForce.GTC,
                price, quantity, 1_000 + sequence));
    }

    List<EngineEvent> ioc(long account, Side side, long price, long quantity) {
        return place(new Order(nextOrderId++, account, XYZ, side, OrderType.LIMIT, TimeInForce.IOC,
                price, quantity, 1_000 + sequence));
    }

    List<EngineEvent> market(long account, Side side, long quantity) {
        return place(Order.market(nextOrderId++, account, XYZ, side, quantity, 1_000 + sequence));
    }

    List<EngineEvent> place(Order order) {
        return book.apply(new PlaceOrder(++sequence, order));
    }

    List<EngineEvent> cancel(long account, long orderId) {
        return book.apply(new CancelOrder(++sequence, 1_000 + sequence, XYZ, orderId, account));
    }
}
