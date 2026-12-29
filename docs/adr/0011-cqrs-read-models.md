# 0011 — CQRS read models in `query`

Status: Accepted · Date: 2026-12-29

## Context
The engine's book lives in memory on writer threads; letting HTTP reads touch
it would break the single-writer rule. Reads also need shapes the engine does
not keep (order history, recent trades per symbol).

## Decision
`query` consumes `matchbook.events` and maintains read models in Postgres
(order status, trades) and in memory (top-of-book and depth per symbol, fed
to WebSocket). Read models record the last applied sequence per symbol and
ignore duplicates; a gap triggers a rebuild from the topic.

## Consequences
+ Reads never touch writer threads; read and write sides scale separately.
− Reads are eventually consistent: `POST /orders` returns the accepted order,
  but `GET` may lag by milliseconds. Documented in the API.
