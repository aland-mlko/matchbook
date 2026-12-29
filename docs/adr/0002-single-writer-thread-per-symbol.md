# 0002 — One writer thread per symbol

Status: Accepted · Date: 2026-12-29

## Context
An order book is a heavily mutated structure where every operation depends
on the previous one. Locking it makes matching slow and hard to reason about.
Order books for different symbols are fully independent.

## Decision
Each symbol has one `SymbolWorker`: a platform thread that owns that symbol's
`OrderBook` and drains a bounded inbound queue of sequenced commands. Only
that thread reads or writes the book. Results leave as events through an
`EventSink`. No locks inside `engine` book code.

## Consequences
+ Matching code is plain single-threaded code: simple, testable, deterministic.
+ Symbols scale across cores; a hot symbol cannot block another.
+ Backpressure is explicit: a full queue rejects the command (`EngineBusy`).
− One symbol's throughput is bounded by one core. Acceptable for a simulator.
− Many symbols ⇒ many threads. Fine at portfolio scale (tens of symbols);
  a pool of workers each owning several symbols is the documented next step.
- Platform threads, not virtual threads: these are long-lived, CPU-bound
  loops, which is what virtual threads are not for.

## Alternatives
- Lock per book: contention and lock-ordering bugs, no gain in determinism.
- LMAX Disruptor: faster queues, but an external dependency in `engine`.
  Revisit only if JMH (Phase 5) shows the queue is the bottleneck.

## As built (Phase 2)
- `SymbolWorker` drains a bounded queue of tasks on its own platform thread
  named `engine-<symbol>`. Commands, snapshots and shutdown are all tasks, so
  even reading the book happens on the writer thread and needs no lock.
- Backpressure is checked by the `Sequencer` *before* a sequence number is
  assigned. A refused command (`ENGINE_BUSY`) never reaches the journal, so
  replay cannot see a command the live system dropped.
- If a worker throws, it records the failure and refuses further work for
  that symbol only. Other symbols keep trading.
