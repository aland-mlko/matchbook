# 0003 — Sequenced commands, event log and deterministic replay

Status: Accepted · Date: 2026-12-29

## Context
We must be able to rebuild exactly the same order book after a restart and
prove it in a test. Read models (ledger, query) need an ordered stream of facts.

## Decision
- A `Sequencer` stamps each accepted command with a global sequence number
  and a timestamp. The engine takes time and ids only from the command; it
  never calls the clock, `Random` or `UUID.randomUUID()`.
- Commands are appended to a `CommandJournal` before they are processed.
  The engine emits events (`OrderAccepted`, `TradeExecuted`, `OrderCancelled`,
  `OrderRejected`, ...) with a per-symbol sequence.
- Source of truth for recovery: the command journal (replay inputs through
  the same deterministic code). Events are the integration stream; they also
  allow a book rebuild, which the replay test checks as a second path.
- In Phase 3 the event stream is published to Kafka topic
  `matchbook.events`, key = symbol, so per-symbol order is preserved.
  Consumers are idempotent by `(symbol, sequence)`.

## Consequences
+ Replay test: same journal ⇒ identical `BookSnapshot` and identical events.
+ Determinism makes bugs reproducible from a journal file.
− Any hidden non-determinism (HashMap iteration order, time) breaks replay;
  the replay test over many seeds is the guard.
− Publishing to Kafka after matching is not atomic with the journal append.
  We accept at-least-once delivery and idempotent consumers; on restart the
  engine re-publishes events after the last acknowledged sequence.

## Alternatives
- Event sourcing only (no command journal): rebuilding from events skips the
  matching logic, so it cannot catch matching non-determinism.
- Database as the book's source of truth: too slow for matching, and it hides
  the design this project is meant to show.
