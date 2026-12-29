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
