package dev.matchbook.engine.command;

import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.order.Order;

import java.util.Objects;

public record PlaceOrder(long sequence, Order order) implements Command {
    public PlaceOrder {
        Objects.requireNonNull(order, "order");
    }

    @Override
    public long timestamp() {
        return order.timestamp();
    }

    @Override
    public Instrument instrument() {
        return order.instrument();
    }
}
