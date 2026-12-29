# 0007 — Immutable records for orders, commands and events

Status: Accepted · Date: 2026-12-29

## Problem it solves
Commands and events cross threads (API → worker → sink → Kafka) and are
replayed. Mutable messages shared between threads cause data races, and an
event that can change after it was published breaks replay.

## Decision
- Commands (`PlaceOrder`, `CancelOrder`) and events are `record`s in sealed
  interfaces (`Command`, `EngineEvent`), so `switch` is exhaustive and the
  compiler finds unhandled cases.
- `Order` is an immutable record describing the request. A resting order's
  changing state (remaining quantity, lifecycle state) lives in a
  `WorkingOrder` record that the book *replaces* on each fill; the book's
  level queue holds the current value.
- Records validate in their compact constructors.

## Consequences
+ Safe publication across threads with no extra synchronisation.
+ Events are values: easy to compare in the replay test.
− Replacing `WorkingOrder` on each partial fill allocates. If JMH shows this
  matters, the fallback is a mutable entry *private to the writer thread*,
  never published — recorded as a new ADR if taken.
