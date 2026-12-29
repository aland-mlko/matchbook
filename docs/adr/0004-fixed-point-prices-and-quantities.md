# 0004 — Fixed-point `long` for prices, quantities and money

Status: Accepted · Date: 2026-12-29

## Context
`double` cannot represent prices like 0.1 exactly; `BigDecimal` is exact but
allocates on every operation and is slow on the matching hot path.

## Decision
Inside `engine`, `risk` and `ledger`, prices are `long` ticks, quantities are
`long` lots, money is `long` minor units. The `Instrument` defines tick size,
lot size and scale. Conversion to and from decimal strings happens only at
the API edge. Arithmetic that can overflow uses `Math.multiplyExact`.

## Consequences
+ Exact, fast, allocation-free comparisons and arithmetic.
− Every boundary must convert correctly; covered by tests at the API edge.
− Overflow is possible for absurd values; caught by `*Exact` and by the risk
  chain's max-notional check.
