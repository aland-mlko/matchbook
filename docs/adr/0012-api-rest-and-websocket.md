# 0012 — REST for commands and queries, WebSocket for market data

Status: Accepted · Date: 2026-12-29

## Decision
- REST (Spring MVC, virtual threads enabled) for placing/cancelling orders
  and reading state. Errors as RFC 9457 Problem Details with risk reason codes.
- Plain WebSocket (no STOMP) at `/ws/market/{symbol}`: first a snapshot,
  then deltas, each with a per-symbol sequence so the client detects gaps
  and requests a new snapshot.
- Prices on the wire are decimal strings, never JSON numbers (see ADR 0004).
- Demo auth: static API keys for seeded demo users. Real auth is out of scope.

## Consequences
+ Simple clients (curl, a 200-line JS page) can use it.
− No STOMP means we write subscription handling ourselves; it is small.
