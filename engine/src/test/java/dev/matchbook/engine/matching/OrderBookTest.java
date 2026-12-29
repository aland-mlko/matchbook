package dev.matchbook.engine.matching;

import dev.matchbook.engine.event.CancelReason;
import dev.matchbook.engine.event.CancelRejectReason;
import dev.matchbook.engine.event.CancelRejected;
import dev.matchbook.engine.event.EngineEvent;
import dev.matchbook.engine.event.OrderAccepted;
import dev.matchbook.engine.event.OrderCancelled;
import dev.matchbook.engine.event.OrderRejected;
import dev.matchbook.engine.event.RejectReason;
import dev.matchbook.engine.event.TradeExecuted;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.OrderState;
import dev.matchbook.engine.order.OrderType;
import dev.matchbook.engine.order.TimeInForce;
import dev.matchbook.engine.order.WorkingOrder;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.matchbook.engine.matching.BookFixture.ABC;
import static dev.matchbook.engine.matching.BookFixture.XYZ;
import static dev.matchbook.engine.order.Side.BUY;
import static dev.matchbook.engine.order.Side.SELL;
import static org.assertj.core.api.Assertions.assertThat;

class OrderBookTest {
    private static final long ALICE = 1;
    private static final long BOB = 2;
    private static final long CAROL = 3;

    private final BookFixture f = new BookFixture();

    private static List<TradeExecuted> trades(List<EngineEvent> events) {
        return events.stream().filter(TradeExecuted.class::isInstance).map(TradeExecuted.class::cast).toList();
    }

    @Nested
    class Limit_orders {
        @Test
        void rest_on_the_book_when_nothing_crosses() {
            List<EngineEvent> events = f.limit(ALICE, BUY, 100, 10);

            assertThat(events).singleElement().isInstanceOf(OrderAccepted.class);
            assertThat(f.book.bestBid()).hasValue(100);
            assertThat(f.book.bestAsk()).isEmpty();
            assertThat(f.book.find(f.lastOrderId())).get()
                    .satisfies(o -> {
                        assertThat(o.remaining()).isEqualTo(10);
                        assertThat(o.state()).isEqualTo(OrderState.NEW);
                    });
        }

        @Test
        void a_buy_below_the_best_ask_does_not_trade() {
            f.limit(ALICE, SELL, 105, 10);
            List<EngineEvent> events = f.limit(BOB, BUY, 100, 10);

            assertThat(trades(events)).isEmpty();
            assertThat(f.book.bestBid()).hasValue(100);
            assertThat(f.book.bestAsk()).hasValue(105);
        }

        @Test
        void price_priority_better_price_fills_first() {
            f.limit(ALICE, SELL, 110, 5);
            f.limit(BOB, SELL, 100, 5);
            long bobOrder = f.lastOrderId();

            List<TradeExecuted> trades = trades(f.limit(CAROL, BUY, 110, 5));

            assertThat(trades).singleElement().satisfies(t -> {
                assertThat(t.maker().orderId()).isEqualTo(bobOrder);
                assertThat(t.price()).isEqualTo(100);
            });
            assertThat(f.book.bestAsk()).hasValue(110);
        }

        @Test
        void time_priority_older_order_at_the_same_price_fills_first() {
            f.limit(ALICE, SELL, 100, 5);
            long aliceOrder = f.lastOrderId();
            f.limit(BOB, SELL, 100, 5);
            long bobOrder = f.lastOrderId();

            List<TradeExecuted> trades = trades(f.limit(CAROL, BUY, 100, 5));

            assertThat(trades).singleElement().extracting(t -> t.maker().orderId()).isEqualTo(aliceOrder);
            assertThat(f.book.find(bobOrder)).isPresent();
        }

        @Test
        void trades_at_the_maker_price_not_the_taker_price() {
            f.limit(ALICE, SELL, 100, 5);

            List<TradeExecuted> trades = trades(f.limit(BOB, BUY, 120, 5));

            assertThat(trades).singleElement().extracting(TradeExecuted::price).isEqualTo(100L);
        }

        @Test
        void a_partial_fill_of_the_maker_keeps_its_time_priority() {
            f.limit(ALICE, SELL, 100, 10);
            long aliceOrder = f.lastOrderId();
            f.limit(BOB, SELL, 100, 10);

            f.limit(CAROL, BUY, 100, 4);

            assertThat(f.book.restingOrders(SELL)).first().satisfies(o -> {
                assertThat(o.orderId()).isEqualTo(aliceOrder);
                assertThat(o.remaining()).isEqualTo(6);
                assertThat(o.state()).isEqualTo(OrderState.PARTIALLY_FILLED);
            });
            assertThat(trades(f.limit(CAROL, BUY, 100, 1)))
                    .singleElement().extracting(t -> t.maker().orderId()).isEqualTo(aliceOrder);
        }

        @Test
        void the_unfilled_part_of_the_taker_rests_at_its_limit() {
            f.limit(ALICE, SELL, 100, 4);

            List<EngineEvent> events = f.limit(BOB, BUY, 100, 10);

            assertThat(trades(events)).singleElement().satisfies(t -> {
                assertThat(t.quantity()).isEqualTo(4);
                assertThat(t.taker().remaining()).isEqualTo(6);
                assertThat(t.maker().remaining()).isZero();
            });
            assertThat(f.book.bestAsk()).isEmpty();
            assertThat(f.book.bestBid()).hasValue(100);
            assertThat(f.book.find(f.lastOrderId())).get().satisfies(o -> {
                assertThat(o.remaining()).isEqualTo(6);
                assertThat(o.state()).isEqualTo(OrderState.PARTIALLY_FILLED);
            });
        }

        @Test
        void sweeps_several_levels_until_the_limit_stops_it() {
            f.limit(ALICE, SELL, 100, 2);
            f.limit(ALICE, SELL, 105, 3);
            f.limit(ALICE, SELL, 110, 4);
            f.limit(ALICE, SELL, 115, 5);

            List<TradeExecuted> trades = trades(f.limit(BOB, BUY, 110, 20));

            assertThat(trades).extracting(TradeExecuted::price).containsExactly(100L, 105L, 110L);
            assertThat(trades).extracting(TradeExecuted::quantity).containsExactly(2L, 3L, 4L);
            assertThat(f.book.bestAsk()).hasValue(115);
            assertThat(f.book.bestBid()).hasValue(110);
            assertThat(f.book.find(f.lastOrderId())).get().extracting(WorkingOrder::remaining).isEqualTo(11L);
        }

        @Test
        void an_exact_fill_removes_both_orders_and_the_level() {
            f.limit(ALICE, SELL, 100, 5);

            f.limit(BOB, BUY, 100, 5);

            assertThat(f.book.openOrderCount()).isZero();
            assertThat(f.book.depth(SELL, 10)).isEmpty();
            assertThat(f.book.depth(BUY, 10)).isEmpty();
        }

        @Test
        void a_sell_matches_the_highest_bid_first() {
            f.limit(ALICE, BUY, 95, 5);
            f.limit(ALICE, BUY, 100, 5);

            assertThat(trades(f.limit(BOB, SELL, 90, 5)))
                    .singleElement().extracting(TradeExecuted::price).isEqualTo(100L);
        }
    }

    @Nested
    class Immediate_or_cancel {
        @Test
        void the_remainder_is_cancelled_and_never_rests() {
            f.limit(ALICE, SELL, 100, 3);

            List<EngineEvent> events = f.ioc(BOB, BUY, 100, 10);

            assertThat(events).hasSize(3);
            assertThat(events.get(0)).isInstanceOf(OrderAccepted.class);
            assertThat(events.get(1)).isInstanceOf(TradeExecuted.class);
            assertThat(events.get(2)).isInstanceOfSatisfying(OrderCancelled.class, c -> {
                assertThat(c.cancelledQuantity()).isEqualTo(7);
                assertThat(c.reason()).isEqualTo(CancelReason.UNFILLED_REMAINDER);
            });
            assertThat(f.book.bestBid()).isEmpty();
        }

        @Test
        void a_fully_filled_ioc_produces_no_cancel() {
            f.limit(ALICE, SELL, 100, 10);

            assertThat(f.ioc(BOB, BUY, 100, 10)).noneMatch(OrderCancelled.class::isInstance);
        }
    }

    @Nested
    class Market_orders {
        @Test
        void on_an_empty_book_are_accepted_then_cancelled() {
            List<EngineEvent> events = f.market(ALICE, BUY, 10);

            assertThat(events).hasSize(2);
            assertThat(events.get(0)).isInstanceOf(OrderAccepted.class);
            assertThat(events.get(1)).isInstanceOfSatisfying(OrderCancelled.class, c -> {
                assertThat(c.cancelledQuantity()).isEqualTo(10);
                assertThat(c.reason()).isEqualTo(CancelReason.UNFILLED_REMAINDER);
            });
            assertThat(f.book.openOrderCount()).isZero();
        }

        @Test
        void take_any_price_and_cancel_what_is_left() {
            f.limit(ALICE, SELL, 100, 2);
            f.limit(ALICE, SELL, 500, 2);

            List<EngineEvent> events = f.market(BOB, BUY, 5);

            assertThat(trades(events)).extracting(TradeExecuted::price).containsExactly(100L, 500L);
            assertThat(events.getLast()).isInstanceOfSatisfying(OrderCancelled.class,
                    c -> assertThat(c.cancelledQuantity()).isEqualTo(1));
            assertThat(f.book.openOrderCount()).isZero();
        }

        @Test
        void a_market_sell_hits_the_bids() {
            f.limit(ALICE, BUY, 100, 5);

            assertThat(trades(f.market(BOB, SELL, 5)))
                    .singleElement().satisfies(t -> {
                        assertThat(t.takerSide()).isEqualTo(SELL);
                        assertThat(t.price()).isEqualTo(100);
                    });
        }

        @Test
        void with_a_price_are_rejected() {
            Order bad = new Order(99, ALICE, XYZ, BUY, OrderType.MARKET, TimeInForce.IOC, 100, 5, 0);

            assertThat(f.place(bad)).singleElement().isInstanceOfSatisfying(OrderRejected.class,
                    r -> assertThat(r.reason()).isEqualTo(RejectReason.INVALID_PRICE));
        }
    }

    @Nested
    class Cancel {
        @Test
        void removes_a_resting_order() {
            f.limit(ALICE, BUY, 100, 10);
            long id = f.lastOrderId();

            List<EngineEvent> events = f.cancel(ALICE, id);

            assertThat(events).singleElement().isInstanceOfSatisfying(OrderCancelled.class, c -> {
                assertThat(c.orderId()).isEqualTo(id);
                assertThat(c.cancelledQuantity()).isEqualTo(10);
                assertThat(c.reason()).isEqualTo(CancelReason.USER_REQUESTED);
            });
            assertThat(f.book.find(id)).isEmpty();
            assertThat(f.book.bestBid()).isEmpty();
        }

        @Test
        void of_a_partially_filled_order_cancels_only_the_open_quantity() {
            f.limit(ALICE, SELL, 100, 10);
            long id = f.lastOrderId();
            f.limit(BOB, BUY, 100, 4);

            assertThat(f.cancel(ALICE, id)).singleElement().isInstanceOfSatisfying(OrderCancelled.class,
                    c -> assertThat(c.cancelledQuantity()).isEqualTo(6));
        }

        @Test
        void of_a_filled_order_is_rejected() {
            f.limit(ALICE, SELL, 100, 5);
            long id = f.lastOrderId();
            f.limit(BOB, BUY, 100, 5);

            assertCancelRejected(f.cancel(ALICE, id), CancelRejectReason.ORDER_NOT_OPEN);
        }

        @Test
        void of_an_unknown_order_is_rejected() {
            assertCancelRejected(f.cancel(ALICE, 12345), CancelRejectReason.ORDER_NOT_OPEN);
        }

        @Test
        void twice_rejects_the_second_cancel() {
            f.limit(ALICE, BUY, 100, 10);
            long id = f.lastOrderId();
            f.cancel(ALICE, id);

            assertCancelRejected(f.cancel(ALICE, id), CancelRejectReason.ORDER_NOT_OPEN);
        }

        @Test
        void by_another_account_is_rejected_and_the_order_stays() {
            f.limit(ALICE, BUY, 100, 10);
            long id = f.lastOrderId();

            assertCancelRejected(f.cancel(BOB, id), CancelRejectReason.NOT_OWNER);
            assertThat(f.book.find(id)).isPresent();
        }

        @Test
        void keeps_other_orders_at_the_same_level() {
            f.limit(ALICE, BUY, 100, 10);
            long first = f.lastOrderId();
            f.limit(BOB, BUY, 100, 7);

            f.cancel(ALICE, first);

            assertThat(f.book.depth(BUY, 1)).containsExactly(new DepthLevel(100, 7, 1));
        }

        private void assertCancelRejected(List<EngineEvent> events, CancelRejectReason reason) {
            assertThat(events).singleElement().isInstanceOfSatisfying(CancelRejected.class,
                    r -> assertThat(r.reason()).isEqualTo(reason));
        }
    }

    @Nested
    class Self_trade_prevention {
        @Test
        void cancels_the_taker_and_leaves_the_own_resting_order() {
            f.limit(ALICE, SELL, 100, 5);
            long resting = f.lastOrderId();

            List<EngineEvent> events = f.limit(ALICE, BUY, 100, 5);

            assertThat(trades(events)).isEmpty();
            assertThat(events.getLast()).isInstanceOfSatisfying(OrderCancelled.class, c -> {
                assertThat(c.reason()).isEqualTo(CancelReason.SELF_TRADE_PREVENTED);
                assertThat(c.cancelledQuantity()).isEqualTo(5);
            });
            assertThat(f.book.find(resting)).get().extracting(WorkingOrder::remaining).isEqualTo(5L);
            assertThat(f.book.bestBid()).isEmpty();
        }

        @Test
        void stops_after_filling_other_accounts_ahead_of_the_own_order() {
            f.limit(BOB, SELL, 100, 3);
            f.limit(ALICE, SELL, 100, 5);

            List<EngineEvent> events = f.limit(ALICE, BUY, 100, 10);

            assertThat(trades(events)).singleElement().extracting(t -> t.maker().accountId()).isEqualTo(BOB);
            assertThat(events.getLast()).isInstanceOfSatisfying(OrderCancelled.class, c -> {
                assertThat(c.reason()).isEqualTo(CancelReason.SELF_TRADE_PREVENTED);
                assertThat(c.cancelledQuantity()).isEqualTo(7);
            });
        }

        @Test
        void applies_to_market_orders_too() {
            f.limit(ALICE, BUY, 100, 5);

            assertThat(f.market(ALICE, SELL, 5).getLast()).isInstanceOfSatisfying(OrderCancelled.class,
                    c -> assertThat(c.reason()).isEqualTo(CancelReason.SELF_TRADE_PREVENTED));
        }
    }

    @Nested
    class Validation {
        @Test
        void price_off_the_tick_is_rejected() {
            assertRejected(f.limit(ALICE, BUY, 101, 5), RejectReason.INVALID_PRICE);
        }

        @Test
        void zero_or_negative_price_is_rejected() {
            assertRejected(f.limit(ALICE, BUY, 0, 5), RejectReason.INVALID_PRICE);
            assertRejected(f.limit(ALICE, BUY, -5, 5), RejectReason.INVALID_PRICE);
        }

        @Test
        void zero_quantity_is_rejected() {
            assertRejected(f.limit(ALICE, BUY, 100, 0), RejectReason.INVALID_QUANTITY);
        }

        @Test
        void an_order_for_another_instrument_is_rejected() {
            assertRejected(f.place(Order.limit(77, ALICE, ABC, BUY, 100, 5, 0)), RejectReason.WRONG_INSTRUMENT);
        }

        @Test
        void a_duplicate_open_order_id_is_rejected() {
            f.place(Order.limit(77, ALICE, XYZ, BUY, 100, 5, 0));

            assertRejected(f.place(Order.limit(77, ALICE, XYZ, BUY, 95, 5, 0)), RejectReason.DUPLICATE_ORDER_ID);
        }

        @Test
        void a_rejected_order_leaves_the_book_unchanged() {
            f.limit(BOB, SELL, 100, 5);

            f.limit(ALICE, BUY, 102, 5);

            assertThat(f.book.depth(SELL, 10)).containsExactly(new DepthLevel(100, 5, 1));
        }

        private void assertRejected(List<EngineEvent> events, RejectReason reason) {
            assertThat(events).singleElement().isInstanceOfSatisfying(OrderRejected.class,
                    r -> assertThat(r.reason()).isEqualTo(reason));
        }
    }

    @Nested
    class Events {
        @Test
        void have_a_gap_free_sequence_and_carry_the_command() {
            f.limit(ALICE, SELL, 100, 2);
            f.limit(ALICE, SELL, 105, 2);
            List<EngineEvent> events = f.market(BOB, BUY, 5);

            assertThat(events).extracting(e -> e.meta().sequence()).containsExactly(3L, 4L, 5L, 6L);
            assertThat(events).allSatisfy(e -> {
                assertThat(e.meta().commandSequence()).isEqualTo(3);
                assertThat(e.meta().symbol()).isEqualTo("XYZ-USD");
            });
            assertThat(f.book.lastEventSequence()).isEqualTo(6);
        }

        @Test
        void trade_ids_increase_by_one() {
            f.limit(ALICE, SELL, 100, 1);
            f.limit(ALICE, SELL, 100, 1);
            f.limit(ALICE, SELL, 100, 1);

            assertThat(trades(f.market(BOB, BUY, 3))).extracting(TradeExecuted::tradeId).containsExactly(1L, 2L, 3L);
        }
    }

    @Nested
    class Depth {
        @Test
        void aggregates_quantity_and_order_count_per_level_best_first() {
            f.limit(ALICE, BUY, 100, 5);
            f.limit(BOB, BUY, 100, 3);
            f.limit(ALICE, BUY, 95, 2);
            f.limit(ALICE, BUY, 90, 1);

            assertThat(f.book.depth(BUY, 2)).containsExactly(
                    new DepthLevel(100, 8, 2),
                    new DepthLevel(95, 2, 1));
        }

        @Test
        void reflects_partial_fills() {
            f.limit(ALICE, SELL, 100, 10);
            f.limit(BOB, BUY, 100, 4);

            assertThat(f.book.depth(SELL, 1)).containsExactly(new DepthLevel(100, 6, 1));
        }
    }
}
