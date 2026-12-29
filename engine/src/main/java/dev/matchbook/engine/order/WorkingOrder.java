package dev.matchbook.engine.order;

import java.util.Objects;

public record WorkingOrder(Order order, long remaining, OrderState state) {
    public WorkingOrder {
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(state, "state");
        if (remaining < 0 || remaining > order.quantity()) {
            throw new IllegalArgumentException("remaining out of range: " + remaining);
        }
    }

    public static WorkingOrder open(Order order) {
        return new WorkingOrder(order, order.quantity(), OrderState.NEW);
    }

    public WorkingOrder fill(long quantity) {
        if (quantity <= 0 || quantity > remaining) {
            throw new IllegalArgumentException("bad fill quantity " + quantity + " for remaining " + remaining);
        }
        long left = remaining - quantity;
        return new WorkingOrder(order, left, state.onFill(left));
    }

    public WorkingOrder cancel() {
        return new WorkingOrder(order, remaining, state.onCancel());
    }

    public long filled() {
        return order.quantity() - remaining;
    }

    public long orderId() {
        return order.orderId();
    }

    public long accountId() {
        return order.accountId();
    }
}
