# 0009 — Chain of Responsibility for pre-trade risk

Status: Accepted · Date: 2026-12-29

## Problem it solves
Pre-trade checks are many, independent and ordered: cheap stateless checks
(symbol tradable, tick/lot valid) must run before costly stateful ones
(balance reservation), and the first failure should stop the rest with a
specific reason. The list will change (price bands, rate limits).

## Decision
`RiskCheck` has `check(order, ctx)` returning `Pass` or `Reject(reason)`.
A `RiskChain` runs checks in configured order and stops at the first reject.
The last link, `SufficientBalance`, reserves funds through the `BalanceView`
port; if a later step fails, the reservation is released.
Initial chain: `SymbolTradable → OrderShapeValid → PriceBand →
MaxOrderNotional → SufficientBalance`.

## Consequences
+ Each check is small, unit-tested alone, and reports its own reason code.
+ Order is explicit configuration, visible in one place.
− Stateful links (reservation) need compensation if the engine then rejects;
  handled by releasing on `OrderRejected` / `OrderCancelled` events.

## Not chosen
Classic linked handlers (`next.handle(...)`) — a list run by a loop gives the
same behaviour with less ceremony and makes the order easy to read and test.
