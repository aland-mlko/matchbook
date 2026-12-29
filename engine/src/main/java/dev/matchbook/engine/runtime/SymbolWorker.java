package dev.matchbook.engine.runtime;

import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.matching.BookSnapshot;
import dev.matchbook.engine.matching.OrderBook;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;

final class SymbolWorker implements AutoCloseable {
    private final OrderBook book;
    private final EventSink sink;
    private final BlockingQueue<Runnable> tasks;
    private final Thread thread;
    private boolean running = true;
    private volatile RuntimeException failure;

    SymbolWorker(OrderBook book, EventSink sink, int queueCapacity) {
        this.book = book;
        this.sink = sink;
        this.tasks = new ArrayBlockingQueue<>(queueCapacity);
        this.thread = Thread.ofPlatform().name("engine-" + book.instrument().symbol()).unstarted(this::run);
    }

    void start() {
        thread.start();
    }

    boolean hasCapacity() {
        return tasks.remainingCapacity() > 0;
    }

    void submit(Command command) {
        enqueue(() -> sink.publish(book.apply(command)));
    }

    CompletableFuture<BookSnapshot> snapshot() {
        CompletableFuture<BookSnapshot> result = new CompletableFuture<>();
        enqueue(() -> result.complete(book.snapshot()));
        return result;
    }

    RuntimeException failure() {
        return failure;
    }

    @Override
    public void close() {
        if (thread.isAlive()) enqueue(() -> running = false);
        try {
            thread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void enqueue(Runnable task) {
        if (failure != null) throw new IllegalStateException("worker for " + book.instrument() + " has failed", failure);
        try {
            tasks.put(task);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while submitting to " + book.instrument(), e);
        }
    }

    private void run() {
        try {
            while (running) {
                tasks.take().run();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            failure = e;
            tasks.clear();
        }
    }
}
