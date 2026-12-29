package dev.matchbook.engine.matching;

import dev.matchbook.engine.order.WorkingOrder;
import dev.matchbook.engine.order.Side;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;

final class PriceLevel {
    private final Side side;
    private final long price;
    private final LinkedHashMap<Long, WorkingOrder> orders = new LinkedHashMap<>();
    private long totalQuantity;

    PriceLevel(Side side, long price) {
        this.side = side;
        this.price = price;
    }

    Side side() {
        return side;
    }

    long price() {
        return price;
    }

    void add(WorkingOrder order) {
        orders.put(order.orderId(), order);
        totalQuantity += order.remaining();
    }

    WorkingOrder head() {
        return orders.firstEntry().getValue();
    }

    void replace(WorkingOrder before, WorkingOrder after) {
        orders.put(after.orderId(), after);
        totalQuantity += after.remaining() - before.remaining();
    }

    WorkingOrder remove(long orderId) {
        WorkingOrder removed = orders.remove(orderId);
        if (removed != null) totalQuantity -= removed.remaining();
        return removed;
    }

    WorkingOrder get(long orderId) {
        return orders.get(orderId);
    }

    boolean isEmpty() {
        return orders.isEmpty();
    }

    Collection<WorkingOrder> orders() {
        return Collections.unmodifiableCollection(orders.values());
    }

    DepthLevel toDepth() {
        return new DepthLevel(price, totalQuantity, orders.size());
    }
}
