# 0008 — State for the order lifecycle

Status: Accepted · Date: 2026-12-29

## Problem it solves
An order moves New → PartiallyFilled → Filled, or to Cancelled / Rejected.
Bugs in exchanges often come from illegal transitions: fill after cancel,
cancel after full fill, double cancel. The same rules are needed in the
engine and in the `query` read model, which must reject out-of-order events.

## Decision
`OrderState` is an enum where each constant implements the transitions it
allows (`onFill(remaining)`, `onCancel()`, `onReject()`); illegal transitions
throw `IllegalOrderTransition`. Terminal states allow nothing. Both `engine`
and `query` use the same enum.

## Consequences
+ All lifecycle rules live in one small, fully unit-tested type.
+ An enum-based State has no allocation and no class explosion.
− For five states a transition table would also work; the enum keeps the
  behaviour next to each state and reads well in a review.
