package dev.matchbook.engine.sequencer;

import dev.matchbook.engine.command.CancelOrder;
import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.command.PlaceOrder;
import dev.matchbook.engine.journal.InMemoryCommandJournal;
import dev.matchbook.engine.matching.MakerTakerFeeSchedule;
import dev.matchbook.engine.runtime.EventSink;
import dev.matchbook.engine.runtime.MatchingEngine;
import dev.matchbook.engine.sequencer.Submission.Reason;
import dev.matchbook.engine.sequencer.Submission.Refused;
import dev.matchbook.engine.sequencer.Submission.Sequenced;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static dev.matchbook.engine.TestInstruments.REGISTRY;
import static dev.matchbook.engine.order.Side.BUY;
import static dev.matchbook.engine.order.Side.SELL;
import static org.assertj.core.api.Assertions.assertThat;

class SequencerTest {
    private final AtomicLong clock = new AtomicLong(1_000);
    private final TimeSource time = clock::incrementAndGet;
    private final InMemoryCommandJournal journal = new InMemoryCommandJournal();

    @Test
    void assigns_gap_free_sequences_order_ids_and_time() {
        try (MatchingEngine engine = engine(events -> { }, 16)) {
            Sequencer sequencer = new Sequencer(REGISTRY, journal, engine, time);

            Submission first = sequencer.place(OrderRequest.limit(1, "XYZ-USD", BUY, 100, 5));
            Submission second = sequencer.place(OrderRequest.market(2, "ABC-USD", SELL, 3));
            Submission cancel = sequencer.cancel(new CancelRequest(1, "XYZ-USD", 1));

            assertThat(first).isEqualTo(new Sequenced(1, 1));
            assertThat(second).isEqualTo(new Sequenced(2, 2));
            assertThat(cancel).isEqualTo(new Sequenced(3, 1));
        }
        assertThat(journal.readAll()).extracting(Command::sequence).containsExactly(1L, 2L, 3L);
        assertThat(journal.readAll()).extracting(Command::timestamp).containsExactly(1_001L, 1_002L, 1_003L);
        assertThat(journal.readAll().get(2)).isInstanceOf(CancelOrder.class);
    }

    @Test
    void an_unknown_symbol_is_refused_and_never_journaled() {
        try (MatchingEngine engine = engine(events -> { }, 16)) {
            Sequencer sequencer = new Sequencer(REGISTRY, journal, engine, time);

            assertThat(sequencer.place(OrderRequest.limit(1, "NOPE", BUY, 100, 5)))
                    .isEqualTo(new Refused(Reason.UNKNOWN_SYMBOL));
            assertThat(sequencer.cancel(new CancelRequest(1, "NOPE", 1)))
                    .isEqualTo(new Refused(Reason.UNKNOWN_SYMBOL));
        }
        assertThat(journal.readAll()).isEmpty();
    }

    @Test
    void a_full_queue_is_refused_before_sequencing_so_replay_never_sees_it() throws InterruptedException {
        CountDownLatch insideSink = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        EventSink blocking = events -> {
            insideSink.countDown();
            await(release);
        };

        try (MatchingEngine engine = engine(blocking, 1)) {
            Sequencer sequencer = new Sequencer(REGISTRY, journal, engine, time);
            assertThat(sequencer.place(OrderRequest.limit(1, "XYZ-USD", BUY, 100, 1))).isInstanceOf(Sequenced.class);
            assertThat(insideSink.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(sequencer.place(OrderRequest.limit(1, "XYZ-USD", BUY, 100, 1))).isInstanceOf(Sequenced.class);

            Submission third = sequencer.place(OrderRequest.limit(1, "XYZ-USD", BUY, 100, 1));
            Submission otherSymbol = sequencer.place(OrderRequest.limit(1, "ABC-USD", BUY, 100, 1));

            assertThat(third).isEqualTo(new Refused(Reason.ENGINE_BUSY));
            assertThat(otherSymbol).isEqualTo(new Sequenced(3, 3));
            release.countDown();
        }
        assertThat(journal.readAll()).extracting(Command::sequence).containsExactly(1L, 2L, 3L);
    }

    @Test
    void resumes_numbering_from_an_existing_journal() {
        try (MatchingEngine engine = engine(events -> { }, 16)) {
            Sequencer before = new Sequencer(REGISTRY, journal, engine, time);
            before.place(OrderRequest.limit(1, "XYZ-USD", BUY, 100, 5));
            before.place(OrderRequest.limit(1, "XYZ-USD", BUY, 100, 5));
            before.cancel(new CancelRequest(1, "XYZ-USD", 1));
        }

        try (MatchingEngine engine = engine(events -> { }, 16)) {
            Sequencer after = new Sequencer(REGISTRY, journal, engine, time);

            assertThat(after.place(OrderRequest.limit(1, "XYZ-USD", BUY, 100, 5))).isEqualTo(new Sequenced(4, 3));
        }
        assertThat(journal.readAll().getLast()).isInstanceOfSatisfying(PlaceOrder.class,
                p -> assertThat(p.order().orderId()).isEqualTo(3));
    }

    private static MatchingEngine engine(EventSink sink, int capacity) {
        return MatchingEngine.start(REGISTRY, MakerTakerFeeSchedule.free(), sink, capacity);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
