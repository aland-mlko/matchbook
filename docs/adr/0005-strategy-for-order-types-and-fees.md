# 0005 — Strategy for order types and fee schedules

Status: Accepted · Date: 2026-12-29

## Problem it solves
Limit and market orders share the same matching loop (walk the opposite
side best-first while prices cross) but differ in two places: *does the
price cross?* and *what happens to the remainder?* (rest on the book, or
cancel). Fees vary independently: maker/taker rates, maybe tiered later.
Without a seam, these rules become `if (type == MARKET)` branches spread
through the book, and every new type touches matching code.

## Decision
- `OrderTypeStrategy` with `crosses(order, bestOppositePrice)` and
  `onRemainder(order, remaining)` → `Rest | Cancel`. Implementations:
  `LimitOrderStrategy`, `MarketOrderStrategy`. Time-in-force (GTC/IOC) is a property
  that the limit strategy consults, not another strategy.
- `FeeSchedule` with `fee(fill, liquidityRole)` returning minor units.
  Implementation: `MakerTakerFeeSchedule` (basis points, rounding up).
- Strategies are stateless and shared; selected by order type at accept time.

## Implementation note (Phase 1)
`OrderTypeStrategy` is a sealed interface with two implementations.
`FeeSchedule` has one production implementation so far. The interface is
still worth having because the fee policy belongs to the application, not
the engine: `api` configures it, and tests pass in their own (a lambda).

## Consequences
+ One matching loop, tested once; types are small and tested alone.
+ Adding stop or post-only orders later means a new strategy, not a new branch.
− One more indirection on the hot path; JMH in Phase 5 will show whether
  it matters (expected: no, the JIT inlines bimorphic calls).

## Not chosen
A sealed `switch` over order type would also be fine for two types. Strategy
wins because fees are a second, independent axis and because the remainder
rule is the part we expect to grow (post-only, fill-or-kill).
