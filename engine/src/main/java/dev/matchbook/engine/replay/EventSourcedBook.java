package dev.matchbook.engine.replay;

import dev.matchbook.engine.event.CancelRejected;
import dev.matchbook.engine.event.EngineEvent;
import dev.matchbook.engine.event.OrderAccepted;
import dev.matchbook.engine.event.OrderCancelled;
import dev.matchbook.engine.event.OrderRejected;
import dev.matchbook.engine.event.TradeExecuted;
import dev.matchbook.engine.matching.BookSnapshot;
import dev.matchbook.engine.order.Side;
import dev.matchbook.engine.order.WorkingOrder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

public final class EventSourcedBook {
    private final String symbol;
    private final NavigableMap<Long, LinkedHashMap<Long, WorkingOrder>> bids = new TreeMap<>(Comparator.reverseOrder());
    private final NavigableMap<Long, LinkedHashMap<Long, WorkingOrder>> asks = new TreeMap<>();
    private final Map<Long, WorkingOrder> restingById = new HashMap<>();

    private WorkingOrder incoming;
    private long incomingCommand = -1;
    private long lastEventSequence;
    private long lastTradeId;

    public EventSourcedBook(String symbol) {
        this.symbol = symbol;
    }

    public void applyAll(Iterable<EngineEvent> events) {
        events.forEach(this::apply);
    }

    public void apply(EngineEvent event) {
        if (!event.meta().symbol().equals(symbol)) {
            throw new IllegalArgumentException("event for " + event.meta().symbol() + " applied to " + symbol);
        }
        if (event.meta().sequence() != lastEventSequence + 1) {
            throw new IllegalStateException("gap: expected event " + (lastEventSequence + 1)
                    + " but got " + event.meta().sequence());
        }
        lastEventSequence = event.meta().sequence();
        if (event.meta().commandSequence() != incomingCommand) restIncoming();

        switch (event) {
            case OrderAccepted accepted -> {
                incoming = WorkingOrder.open(accepted.order());
                incomingCommand = accepted.meta().commandSequence();
            }
            case TradeExecuted trade -> {
                lastTradeId = trade.tradeId();
                fillResting(trade.maker().orderId(), trade.quantity());
                incoming = incoming.fill(trade.quantity());
            }
            case OrderCancelled cancelled -> {
                if (incoming != null && incoming.orderId() == cancelled.orderId()) {
                    incoming = null;
                } else {
                    removeResting(cancelled.orderId());
                }
            }
            case OrderRejected _, CancelRejected _ -> {
            }
        }
    }

    public BookSnapshot snapshot() {
        restIncoming();
        return new BookSnapshot(symbol, flatten(bids), flatten(asks), lastEventSequence, lastTradeId);
    }

    private void restIncoming() {
        if (incoming != null && incoming.remaining() > 0) {
            levelOf(incoming).put(incoming.orderId(), incoming);
            restingById.put(incoming.orderId(), incoming);
        }
        incoming = null;
        incomingCommand = -1;
    }

    private void fillResting(long orderId, long quantity) {
        WorkingOrder after = resting(orderId).fill(quantity);
        if (after.remaining() == 0) {
            removeResting(orderId);
        } else {
            levelOf(after).put(orderId, after);
            restingById.put(orderId, after);
        }
    }

    private void removeResting(long orderId) {
        WorkingOrder order = resting(orderId);
        LinkedHashMap<Long, WorkingOrder> level = levelOf(order);
        level.remove(orderId);
        restingById.remove(orderId);
        if (level.isEmpty()) sideOf(order.order().side()).remove(order.order().price());
    }

    private WorkingOrder resting(long orderId) {
        WorkingOrder order = restingById.get(orderId);
        if (order == null) throw new IllegalStateException("event refers to unknown resting order " + orderId);
        return order;
    }

    private LinkedHashMap<Long, WorkingOrder> levelOf(WorkingOrder order) {
        return sideOf(order.order().side()).computeIfAbsent(order.order().price(), price -> new LinkedHashMap<>());
    }

    private NavigableMap<Long, LinkedHashMap<Long, WorkingOrder>> sideOf(Side side) {
        return side == Side.BUY ? bids : asks;
    }

    private static List<WorkingOrder> flatten(NavigableMap<Long, LinkedHashMap<Long, WorkingOrder>> side) {
        List<WorkingOrder> orders = new ArrayList<>();
        side.values().forEach(level -> orders.addAll(level.values()));
        return orders;
    }
}
