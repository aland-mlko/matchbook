package dev.matchbook.engine.sequencer;

import dev.matchbook.engine.command.CancelOrder;
import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.command.PlaceOrder;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.instrument.InstrumentRegistry;
import dev.matchbook.engine.journal.CommandJournal;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.runtime.MatchingEngine;
import dev.matchbook.engine.sequencer.Submission.Reason;
import dev.matchbook.engine.sequencer.Submission.Refused;
import dev.matchbook.engine.sequencer.Submission.Sequenced;

import java.util.Optional;

public final class Sequencer {
    private final InstrumentRegistry registry;
    private final CommandJournal journal;
    private final MatchingEngine engine;
    private final TimeSource time;

    private long lastSequence;
    private long lastOrderId;

    public Sequencer(InstrumentRegistry registry, CommandJournal journal, MatchingEngine engine, TimeSource time) {
        this.registry = registry;
        this.journal = journal;
        this.engine = engine;
        this.time = time;
        resumeFrom(journal);
    }

    public synchronized Submission place(OrderRequest request) {
        Optional<Instrument> instrument = registry.find(request.symbol());
        if (instrument.isEmpty()) return new Refused(Reason.UNKNOWN_SYMBOL);
        if (!engine.hasCapacity(instrument.get())) return new Refused(Reason.ENGINE_BUSY);

        long orderId = ++lastOrderId;
        Order order = new Order(orderId, request.accountId(), instrument.get(), request.side(), request.type(),
                request.timeInForce(), request.price(), request.quantity(), time.now());
        return dispatch(new PlaceOrder(++lastSequence, order), orderId);
    }

    public synchronized Submission cancel(CancelRequest request) {
        Optional<Instrument> instrument = registry.find(request.symbol());
        if (instrument.isEmpty()) return new Refused(Reason.UNKNOWN_SYMBOL);
        if (!engine.hasCapacity(instrument.get())) return new Refused(Reason.ENGINE_BUSY);

        return dispatch(new CancelOrder(++lastSequence, time.now(), instrument.get(),
                request.orderId(), request.accountId()), request.orderId());
    }

    private Submission dispatch(Command command, long orderId) {
        journal.append(command);
        engine.submit(command);
        return new Sequenced(command.sequence(), orderId);
    }

    private void resumeFrom(CommandJournal journal) {
        for (Command command : journal.readAll()) {
            lastSequence = Math.max(lastSequence, command.sequence());
            if (command instanceof PlaceOrder place) {
                lastOrderId = Math.max(lastOrderId, place.order().orderId());
            }
        }
    }
}
