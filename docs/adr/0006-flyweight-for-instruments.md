# 0006 — Flyweight for instruments

Status: Accepted · Date: 2026-12-29

## Problem it solves
Every order, event and book level refers to an instrument (symbol, tick size,
lot size, price scale, base/quote assets). Copying those fields into each of
millions of orders and events wastes memory, and lets copies disagree.

## Decision
`Instrument` is an immutable record created once per symbol by an
`InstrumentRegistry` and shared by reference. Orders and events hold either
the shared `Instrument`, or its dense `int` id resolved through
the registry; serialised events carry only the symbol string.
The registry is loaded at start-up and is read-only afterwards, so sharing
across threads needs no locks.

## Consequences
+ One source of truth for tick/lot rules; identity comparison is cheap.
− A registry to pass around (constructor injection, no static singleton,
  so tests can build their own).
- Changing an instrument's rules at runtime is out of scope.
