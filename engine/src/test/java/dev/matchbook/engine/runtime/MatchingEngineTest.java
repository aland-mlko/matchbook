package dev.matchbook.engine.runtime;

import dev.matchbook.engine.command.PlaceOrder;
import dev.matchbook.engine.event.TradeExecuted;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.matching.BookSnapshot;
import dev.matchbook.engine.matching.MakerTakerFeeSchedule;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.Side;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static dev.matchbook.engine.TestInstruments.REGISTRY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MatchingEngineTest {
    private static final Instrument XYZ = REGISTRY.get("XYZ-USD");
    private static final Instrument ABC = REGISTRY.get("ABC-USD");

    @Test
    void each_symbol_is_matched_on_its_own_writer_thread() {
        Set<String> threads = ConcurrentHashMap.newKeySet();
        EventSink recordThread = events -> threads.add(Thread.currentThread().getName());

        try (MatchingEngine engine = MatchingEngine.start(REGISTRY, MakerTakerFeeSchedule.free(), recordThread, 16)) {
            engine.submit(new PlaceOrder(1, Order.limit(1, 1, XYZ, Side.BUY, 100, 1, 0)));
            engine.submit(new PlaceOrder(2, Order.limit(2, 1, ABC, Side.BUY, 100, 1, 0)));
        }

        assertThat(threads).containsExactlyInAnyOrder("engine-XYZ-USD", "engine-ABC-USD");
    }

    @Test
    void commands_for_a_symbol_are_applied_in_submission_order() {
        InMemoryEventLog log = new InMemoryEventLog();
        try (MatchingEngine engine = MatchingEngine.start(REGISTRY, MakerTakerFeeSchedule.free(), log, 16)) {
            engine.submit(new PlaceOrder(1, Order.limit(1, 1, XYZ, Side.SELL, 100, 5, 0)));
            engine.submit(new PlaceOrder(2, Order.limit(2, 2, XYZ, Side.BUY, 100, 5, 0)));
        }

        assertThat(log.events("XYZ-USD")).filteredOn(TradeExecuted.class::isInstance).singleElement()
                .isInstanceOfSatisfying(TradeExecuted.class, t -> assertThat(t.maker().orderId()).isEqualTo(1));
    }

    @Test
    void a_snapshot_is_taken_on_the_writer_thread_after_earlier_commands() {
        try (MatchingEngine engine = MatchingEngine.start(REGISTRY, MakerTakerFeeSchedule.free(), events -> { }, 16)) {
            engine.submit(new PlaceOrder(1, Order.limit(1, 1, XYZ, Side.BUY, 100, 5, 0)));

            BookSnapshot snapshot = engine.snapshot(XYZ).join();

            assertThat(snapshot.bids()).singleElement().satisfies(o -> assertThat(o.orderId()).isEqualTo(1));
            assertThat(snapshot.lastEventSequence()).isEqualTo(1);
        }
    }

    @Test
    void close_finishes_queued_commands_first() {
        InMemoryEventLog log = new InMemoryEventLog();
        MatchingEngine engine = MatchingEngine.start(REGISTRY, MakerTakerFeeSchedule.free(), log, 1_000);
        for (int i = 1; i <= 500; i++) {
            engine.submit(new PlaceOrder(i, Order.limit(i, 1, XYZ, Side.BUY, 100, 1, 0)));
        }

        engine.close();

        assertThat(log.events("XYZ-USD")).hasSize(500);
    }

    @Test
    void a_failing_worker_is_reported_and_refuses_more_work() throws InterruptedException {
        EventSink broken = events -> {
            throw new IllegalStateException("sink down");
        };
        try (MatchingEngine engine = MatchingEngine.start(REGISTRY, MakerTakerFeeSchedule.free(), broken, 16)) {
            engine.submit(new PlaceOrder(1, Order.limit(1, 1, XYZ, Side.BUY, 100, 1, 0)));

            awaitFailure(engine, XYZ);

            assertThat(engine.failure(XYZ)).get().extracting(Throwable::getMessage).isEqualTo("sink down");
            assertThat(engine.failure(ABC)).isEmpty();
            assertThatThrownBy(() -> engine.submit(new PlaceOrder(2, Order.limit(2, 1, XYZ, Side.BUY, 100, 1, 0))))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    private static void awaitFailure(MatchingEngine engine, Instrument instrument) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (engine.failure(instrument).isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(5);
        }
    }
}
