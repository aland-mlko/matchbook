package dev.matchbook.engine.matching;

import dev.matchbook.engine.command.CancelOrder;
import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.command.PlaceOrder;
import dev.matchbook.engine.event.CancelReason;
import dev.matchbook.engine.event.CancelRejectReason;
import dev.matchbook.engine.event.CancelRejected;
import dev.matchbook.engine.event.EngineEvent;
import dev.matchbook.engine.event.EventMeta;
import dev.matchbook.engine.event.OrderAccepted;
import dev.matchbook.engine.event.OrderCancelled;
import dev.matchbook.engine.event.OrderRejected;
import dev.matchbook.engine.event.RejectReason;
import dev.matchbook.engine.event.TradeExecuted;
import dev.matchbook.engine.event.TradeParty;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.Side;
import dev.matchbook.engine.order.WorkingOrder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.TreeMap;

public final class OrderBook {
    private final Instrument instrument;
    private final FeeSchedule fees;
    private final NavigableMap<Long, PriceLevel> bids = new TreeMap<>(Comparator.reverseOrder());
    private final NavigableMap<Long, PriceLevel> asks = new TreeMap<>();
    private final Map<Long, PriceLevel> levelByOrderId = new HashMap<>();

    private long lastEventSequence;
    private long lastTradeId;

    public OrderBook(Instrument instrument, FeeSchedule fees) {
        this.instrument = Objects.requireNonNull(instrument, "instrument");
        this.fees = Objects.requireNonNull(fees, "fees");
    }

    public Instrument instrument() {
        return instrument;
    }

    public List<EngineEvent> apply(Command command) {
        List<EngineEvent> events = new ArrayList<>(4);
        switch (command) {
            case PlaceOrder place -> place(place, events);
            case CancelOrder cancel -> cancel(cancel, events);
        }
        return events;
    }

    private void place(PlaceOrder command, List<EngineEvent> events) {
        Order order = command.order();
        OrderTypeStrategy strategy = OrderTypeStrategy.of(order.type());

        Optional<RejectReason> rejection = validate(order, strategy);
        if (rejection.isPresent()) {
            events.add(new OrderRejected(nextMeta(command), order.orderId(), order.accountId(), rejection.get()));
            return;
        }
        events.add(new OrderAccepted(nextMeta(command), order));

        Match match = match(command, strategy, events);
        WorkingOrder taker = match.taker();
        if (taker.remaining() == 0) return;

        if (match.stoppedBySelfTrade()) {
            cancelIncoming(command, taker, CancelReason.SELF_TRADE_PREVENTED, events);
        } else if (strategy.onRemainder(order) == Remainder.REST) {
            rest(taker);
        } else {
            cancelIncoming(command, taker, CancelReason.UNFILLED_REMAINDER, events);
        }
    }

    private Optional<RejectReason> validate(Order order, OrderTypeStrategy strategy) {
        if (order.instrument() != instrument) return Optional.of(RejectReason.WRONG_INSTRUMENT);
        if (!instrument.isValidQuantity(order.quantity())) return Optional.of(RejectReason.INVALID_QUANTITY);
        if (levelByOrderId.containsKey(order.orderId())) return Optional.of(RejectReason.DUPLICATE_ORDER_ID);
        return strategy.validate(order);
    }

    private record Match(WorkingOrder taker, boolean stoppedBySelfTrade) {
    }

    private Match match(PlaceOrder command, OrderTypeStrategy strategy, List<EngineEvent> events) {
        Order order = command.order();
        WorkingOrder taker = WorkingOrder.open(order);
        NavigableMap<Long, PriceLevel> opposite = sideOf(order.side().opposite());

        while (taker.remaining() > 0 && !opposite.isEmpty()) {
            PriceLevel level = opposite.firstEntry().getValue();
            if (!strategy.crosses(order, level.price())) break;

            WorkingOrder maker = level.head();
            if (maker.accountId() == order.accountId()) return new Match(taker, true);

            long quantity = Math.min(taker.remaining(), maker.remaining());
            WorkingOrder makerAfter = maker.fill(quantity);
            taker = taker.fill(quantity);
            events.add(trade(command, level.price(), quantity, makerAfter, taker));

            if (makerAfter.remaining() == 0) {
                remove(level, maker.orderId());
            } else {
                level.replace(maker, makerAfter);
            }
        }
        return new Match(taker, false);
    }

    private TradeExecuted trade(PlaceOrder command, long price, long quantity,
                                WorkingOrder maker, WorkingOrder taker) {
        return new TradeExecuted(
                nextMeta(command),
                ++lastTradeId,
                price,
                quantity,
                taker.order().side(),
                party(maker, price, quantity, LiquidityRole.MAKER),
                party(taker, price, quantity, LiquidityRole.TAKER));
    }

    private TradeParty party(WorkingOrder order, long price, long quantity, LiquidityRole role) {
        return new TradeParty(order.orderId(), order.accountId(), order.remaining(),
                fees.fee(instrument, price, quantity, role));
    }

    private void rest(WorkingOrder order) {
        Side side = order.order().side();
        PriceLevel level = sideOf(side).computeIfAbsent(order.order().price(), price -> new PriceLevel(side, price));
        level.add(order);
        levelByOrderId.put(order.orderId(), level);
    }

    private void cancelIncoming(PlaceOrder command, WorkingOrder taker, CancelReason reason, List<EngineEvent> events) {
        WorkingOrder cancelled = taker.cancel();
        events.add(new OrderCancelled(nextMeta(command), cancelled.orderId(), cancelled.accountId(),
                cancelled.remaining(), reason));
    }

    private void cancel(CancelOrder command, List<EngineEvent> events) {
        PriceLevel level = command.instrument() == instrument ? levelByOrderId.get(command.orderId()) : null;
        if (level == null) {
            events.add(cancelRejected(command, CancelRejectReason.ORDER_NOT_OPEN));
            return;
        }
        WorkingOrder resting = level.get(command.orderId());
        if (resting.accountId() != command.accountId()) {
            events.add(cancelRejected(command, CancelRejectReason.NOT_OWNER));
            return;
        }
        WorkingOrder cancelled = resting.cancel();
        remove(level, command.orderId());
        events.add(new OrderCancelled(nextMeta(command), cancelled.orderId(), cancelled.accountId(),
                cancelled.remaining(), CancelReason.USER_REQUESTED));
    }

    private CancelRejected cancelRejected(CancelOrder command, CancelRejectReason reason) {
        return new CancelRejected(nextMeta(command), command.orderId(), command.accountId(), reason);
    }

    private void remove(PriceLevel level, long orderId) {
        level.remove(orderId);
        levelByOrderId.remove(orderId);
        if (level.isEmpty()) sideOf(level.side()).remove(level.price());
    }

    private NavigableMap<Long, PriceLevel> sideOf(Side side) {
        return side == Side.BUY ? bids : asks;
    }

    private EventMeta nextMeta(Command command) {
        return new EventMeta(instrument.symbol(), ++lastEventSequence, command.sequence(), command.timestamp());
    }

    public OptionalLong bestBid() {
        return bids.isEmpty() ? OptionalLong.empty() : OptionalLong.of(bids.firstKey());
    }

    public OptionalLong bestAsk() {
        return asks.isEmpty() ? OptionalLong.empty() : OptionalLong.of(asks.firstKey());
    }

    public List<DepthLevel> depth(Side side, int maxLevels) {
        return sideOf(side).values().stream().limit(maxLevels).map(PriceLevel::toDepth).toList();
    }

    public Optional<WorkingOrder> find(long orderId) {
        return Optional.ofNullable(levelByOrderId.get(orderId)).map(level -> level.get(orderId));
    }

    public List<WorkingOrder> restingOrders(Side side) {
        return sideOf(side).values().stream().flatMap(level -> level.orders().stream()).toList();
    }

    public int openOrderCount() {
        return levelByOrderId.size();
    }

    public long lastEventSequence() {
        return lastEventSequence;
    }

    public BookSnapshot snapshot() {
        return new BookSnapshot(instrument.symbol(), restingOrders(Side.BUY), restingOrders(Side.SELL),
                lastEventSequence, lastTradeId);
    }
}
