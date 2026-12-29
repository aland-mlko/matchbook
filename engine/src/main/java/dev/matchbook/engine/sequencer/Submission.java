package dev.matchbook.engine.sequencer;

public sealed interface Submission {
    record Sequenced(long sequence, long orderId) implements Submission {
    }

    record Refused(Reason reason) implements Submission {
    }

    enum Reason {
        UNKNOWN_SYMBOL,
        ENGINE_BUSY
    }
}
