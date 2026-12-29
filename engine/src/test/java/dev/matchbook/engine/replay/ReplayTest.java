package dev.matchbook.engine.replay;

import dev.matchbook.engine.event.EngineEvent;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.journal.FileCommandJournal;
import dev.matchbook.engine.matching.BookSnapshot;
import dev.matchbook.engine.matching.FeeSchedule;
import dev.matchbook.engine.matching.MakerTakerFeeSchedule;
import dev.matchbook.engine.order.OrderType;
import dev.matchbook.engine.order.Side;
import dev.matchbook.engine.order.TimeInForce;
import dev.matchbook.engine.runtime.InMemoryEventLog;
import dev.matchbook.engine.runtime.MatchingEngine;
import dev.matchbook.engine.sequencer.CancelRequest;
import dev.matchbook.engine.sequencer.OrderRequest;
import dev.matchbook.engine.sequencer.Sequencer;
import dev.matchbook.engine.sequencer.Submission;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.LongStream;

import static dev.matchbook.engine.TestInstruments.REGISTRY;
import static org.assertj.core.api.Assertions.assertThat;

class ReplayTest {
    private static final int COMMANDS = 5_000;
    private static final FeeSchedule FEES = new MakerTakerFeeSchedule(10, 25);

    @TempDir
    Path dir;

    static LongStream seeds() {
        return LongStream.rangeClosed(1, 20);
    }

    @ParameterizedTest(name = "seed {0}")
    @MethodSource("seeds")
    void replaying_the_journal_rebuilds_identical_books_and_events(long seed) {
        Path journalFile = dir.resolve("commands-" + seed + ".log");

        InMemoryEventLog liveEvents = new InMemoryEventLog();
        Map<String, BookSnapshot> liveBooks;
        try (FileCommandJournal journal = new FileCommandJournal(journalFile, REGISTRY);
             MatchingEngine live = MatchingEngine.start(REGISTRY, FEES, liveEvents, 1_024)) {
            AtomicLong clock = new AtomicLong();
            Sequencer sequencer = new Sequencer(REGISTRY, journal, live, clock::incrementAndGet);
            new Workload(seed).run(sequencer, COMMANDS);
            liveBooks = snapshots(live);
        }

        InMemoryEventLog replayedEvents = new InMemoryEventLog();
        Map<String, BookSnapshot> replayedBooks;
        try (FileCommandJournal journal = new FileCommandJournal(journalFile, REGISTRY);
             MatchingEngine replay = MatchingEngine.start(REGISTRY, FEES, replayedEvents, 1_024)) {
            replay.submitAll(journal.readAll());
            replayedBooks = snapshots(replay);
        }

        for (Instrument instrument : REGISTRY.all()) {
            String symbol = instrument.symbol();
            List<EngineEvent> events = liveEvents.events(symbol);

            assertThat(events).as("%s produced events", symbol).isNotEmpty();
            assertThat(replayedEvents.events(symbol)).as("%s events", symbol).isEqualTo(events);
            assertThat(replayedBooks.get(symbol)).as("%s book from journal", symbol).isEqualTo(liveBooks.get(symbol));

            EventSourcedBook fromEvents = new EventSourcedBook(symbol);
            fromEvents.applyAll(events);
            assertThat(fromEvents.snapshot()).as("%s book from events", symbol).isEqualTo(liveBooks.get(symbol));
        }
    }

    private static Map<String, BookSnapshot> snapshots(MatchingEngine engine) {
        Map<String, BookSnapshot> books = new HashMap<>();
        for (Instrument instrument : REGISTRY.all()) {
            books.put(instrument.symbol(), engine.snapshot(instrument).join());
        }
        return books;
    }

    private static final class Workload {
        private final Random random;
        private final Map<String, List<long[]>> placed = new HashMap<>();

        Workload(long seed) {
            this.random = new Random(seed);
        }

        void run(Sequencer sequencer, int commands) {
            for (int i = 0; i < commands; i++) {
                Instrument instrument = REGISTRY.get(random.nextInt(REGISTRY.all().size()));
                long account = 1 + random.nextInt(6);
                if (random.nextInt(100) < 20) {
                    cancel(sequencer, instrument, account);
                } else {
                    place(sequencer, instrument, account);
                }
            }
        }

        private void place(Sequencer sequencer, Instrument instrument, long account) {
            Side side = random.nextBoolean() ? Side.BUY : Side.SELL;
            int kind = random.nextInt(100);
            OrderType type = kind < 10 ? OrderType.MARKET : OrderType.LIMIT;
            TimeInForce tif = kind < 10 || kind >= 85 ? TimeInForce.IOC : TimeInForce.GTC;
            long price = type == OrderType.MARKET ? 0 : price(instrument, side);
            long quantity = instrument.lotSize() * (1 + random.nextInt(20));
            if (random.nextInt(100) < 2) quantity += 1;

            Submission result = sequencer.place(new OrderRequest(account, instrument.symbol(), side, type, tif,
                    price, quantity));
            if (result instanceof Submission.Sequenced sequenced) {
                placed.computeIfAbsent(instrument.symbol(), s -> new ArrayList<>())
                        .add(new long[] {sequenced.orderId(), account});
            }
        }

        private long price(Instrument instrument, Side side) {
            long mid = 1_000 * instrument.tickSize();
            long offset = (random.nextInt(21) - (side == Side.BUY ? 12 : 8)) * instrument.tickSize();
            long price = mid + offset;
            return random.nextInt(100) < 2 ? price + 1 : price;
        }

        private void cancel(Sequencer sequencer, Instrument instrument, long account) {
            List<long[]> orders = placed.getOrDefault(instrument.symbol(), List.of());
            if (orders.isEmpty() || random.nextInt(10) == 0) {
                sequencer.cancel(new CancelRequest(account, instrument.symbol(), 1 + random.nextInt(10_000)));
                return;
            }
            long[] target = orders.get(random.nextInt(orders.size()));
            long owner = random.nextInt(10) == 0 ? account : target[1];
            sequencer.cancel(new CancelRequest(owner, instrument.symbol(), target[0]));
        }
    }
}
