# Architecture decision records

| #    | Decision                                      | Status   |
|------|-----------------------------------------------|----------|
| 0001 | [Modular monolith with Maven modules](0001-modular-monolith-maven-modules.md) | Accepted |
| 0002 | [One writer thread per symbol](0002-single-writer-thread-per-symbol.md) | Accepted |
| 0003 | [Sequenced commands, event log, replay](0003-event-log-and-deterministic-replay.md) | Accepted |
| 0004 | [Fixed-point prices and money](0004-fixed-point-prices-and-quantities.md) | Accepted |
| 0005 | [Strategy for order types and fees](0005-strategy-for-order-types-and-fees.md) | Accepted |
| 0006 | [Flyweight for instruments](0006-flyweight-for-instruments.md) | Accepted |
| 0007 | [Immutable records for orders and events](0007-immutable-records-for-orders-and-events.md) | Accepted |
| 0008 | [State for the order lifecycle](0008-state-pattern-for-order-lifecycle.md) | Accepted |
| 0009 | [Chain of Responsibility for risk](0009-chain-of-responsibility-for-risk.md) | Accepted |
| 0010 | [Double-entry ledger](0010-double-entry-ledger.md) | Accepted |
| 0011 | [CQRS read models](0011-cqrs-read-models.md) | Accepted |
| 0012 | [REST and WebSocket API](0012-api-rest-and-websocket.md) | Accepted |
| 0013 | [Observability, measured numbers only](0013-observability-and-measured-numbers.md) | Accepted |

Format: Status · Context/Problem · Decision · Consequences · Alternatives.
Pattern ADRs (0005–0009) start with the problem the pattern solves.
Statuses move to Accepted after owner review. A reversal is a new ADR that
supersedes the old one.
