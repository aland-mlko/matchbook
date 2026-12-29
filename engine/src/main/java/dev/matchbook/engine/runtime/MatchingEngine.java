package dev.matchbook.engine.runtime;

import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.instrument.InstrumentRegistry;
import dev.matchbook.engine.matching.BookSnapshot;
import dev.matchbook.engine.matching.FeeSchedule;
import dev.matchbook.engine.matching.OrderBook;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public final class MatchingEngine implements AutoCloseable {
    private final List<SymbolWorker> workers;

    private MatchingEngine(List<SymbolWorker> workers) {
        this.workers = workers;
    }

    public static MatchingEngine start(InstrumentRegistry registry, FeeSchedule fees, EventSink sink, int queueCapacity) {
        List<SymbolWorker> workers = registry.all().stream()
                .map(instrument -> new SymbolWorker(new OrderBook(instrument, fees), sink, queueCapacity))
                .toList();
        workers.forEach(SymbolWorker::start);
        return new MatchingEngine(workers);
    }

    public boolean hasCapacity(Instrument instrument) {
        return worker(instrument).hasCapacity();
    }

    public void submit(Command command) {
        worker(command.instrument()).submit(command);
    }

    public void submitAll(Iterable<Command> commands) {
        commands.forEach(this::submit);
    }

    public CompletableFuture<BookSnapshot> snapshot(Instrument instrument) {
        return worker(instrument).snapshot();
    }

    public Optional<RuntimeException> failure(Instrument instrument) {
        return Optional.ofNullable(worker(instrument).failure());
    }

    @Override
    public void close() {
        workers.forEach(SymbolWorker::close);
    }

    private SymbolWorker worker(Instrument instrument) {
        return workers.get(instrument.id());
    }
}
