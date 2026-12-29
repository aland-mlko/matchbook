# 0010 — Double-entry ledger in PostgreSQL

Status: Accepted · Date: 2026-12-29

## Context
Balances must be explainable and must never drift. Updating a `balance`
column in place loses the reason for each change.

## Decision
- Accounts per (user, asset, kind) where kind ∈ {available, reserved},
  plus system accounts (fees, exchange).
- Every change is a journal entry with ≥2 lines whose amounts sum to zero
  per asset, written in one transaction. Balances are derived (with a cached
  balance row updated in the same transaction for fast reads).
- Reservation: available → reserved when risk accepts an order. Settlement
  from `TradeExecuted`: reserved → counterparty available, fee → fee account.
- Idempotency: entry has a unique key from the event `(symbol, sequence)`.
- Flyway for schema migrations.

## Consequences
+ Trial balance (sum of all lines per asset = 0) is an invariant we test.
+ Every balance has an audit trail.
− More rows and a little more code than a balance column.
