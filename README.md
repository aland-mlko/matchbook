# matchbook

A simulated trading exchange built to show software architecture and design
choices. No real money, no real market data.

Java 25 · Spring Boot 4 · PostgreSQL · Kafka · Docker · Prometheus · Grafana

## Status

| Phase | Scope                                              | State       |
|-------|----------------------------------------------------|-------------|
| 1     | Matching engine: limit and market orders, tests    | Done        |
| 2     | Event log and a replay test that rebuilds the book | Done        |
| 3     | REST API, pre-trade risk, double-entry ledger      | Next        |
| 4     | Live WebSocket prices and an order book screen     | Planned     |
| 5     | JMH benchmarks, load tests, dashboards, CI         | Planned     |

Details in [docs/PLAN.md](docs/PLAN.md).

## Architecture

```
 REST / WebSocket
        │
     ┌──▼──┐
     │ api │  Spring Boot: controllers, wiring, Kafka adapters
     └──┬──┘
        │ PlaceOrder
     ┌──▼───┐
     │ risk │  chain of pre-trade checks
     └──┬───┘
        │
 ┌──────▼───────────────────────┐
 │ engine (plain Java)          │
 │ one writer thread per symbol │
 └──────┬───────────────────────┘
        │ events
 ┌──────▼──────┐
 │  event log  │  Kafka, keyed by symbol
 └──┬───────┬──┘
    │       │
 ┌──▼────┐ ┌▼──────┐
 │ledger │ │ query │  read models, live prices
 └───────┘ └───────┘
```

Writes go `api → risk → engine → event log`. Reads come from `ledger` and
`query`, which are built from the event log (CQRS). The engine never sees
an HTTP request or a database.

| Module   | Responsibility                                  | Framework  |
|----------|-------------------------------------------------|------------|
| `engine` | Order book, matching, order types, fees, events | none (JDK) |
| `risk`   | Pre-trade checks                                | none       |
| `ledger` | Double-entry balances                           | Spring     |
| `query`  | Read models                                     | Spring     |
| `api`    | REST, WebSocket, wiring                         | Spring     |

Dependencies point one way: `api → {risk, ledger, query} → engine`.
The build fails if `engine` gains a runtime dependency (Maven enforcer) or
touches Spring, Kafka, JDBC, the clock or a random source (ArchUnit).

## Design patterns, and why each one is here

Each pattern is used because it fixes a specific problem. The reasoning,
including what was rejected, is in the linked decision record.

| Pattern | Where | Problem it solves | ADR |
|---|---|---|---|
| **Strategy** (order types) | [`OrderTypeStrategy`](engine/src/main/java/dev/matchbook/engine/matching/OrderTypeStrategy.java), [`LimitOrderStrategy`](engine/src/main/java/dev/matchbook/engine/matching/LimitOrderStrategy.java), [`MarketOrderStrategy`](engine/src/main/java/dev/matchbook/engine/matching/MarketOrderStrategy.java) | Limit and market orders share one matching loop and differ only in *does this price cross?* and *what happens to the rest?* The loop is written once. | [0005](docs/adr/0005-strategy-for-order-types-and-fees.md) |
| **Strategy** (fees) | [`FeeSchedule`](engine/src/main/java/dev/matchbook/engine/matching/FeeSchedule.java), [`MakerTakerFeeSchedule`](engine/src/main/java/dev/matchbook/engine/matching/MakerTakerFeeSchedule.java) | Fee policy changes independently of matching and belongs to the business, not the engine. | [0005](docs/adr/0005-strategy-for-order-types-and-fees.md) |
| **Flyweight** | [`InstrumentRegistry`](engine/src/main/java/dev/matchbook/engine/instrument/InstrumentRegistry.java), [`Instrument`](engine/src/main/java/dev/matchbook/engine/instrument/Instrument.java) | Every order refers to an instrument. One shared, immutable instance per symbol means no copies that can disagree, and identity comparison. | [0006](docs/adr/0006-flyweight-for-instruments.md) |
| **Immutable records** | [`Order`](engine/src/main/java/dev/matchbook/engine/order/Order.java), [`WorkingOrder`](engine/src/main/java/dev/matchbook/engine/order/WorkingOrder.java), [`command`](engine/src/main/java/dev/matchbook/engine/command), [`event`](engine/src/main/java/dev/matchbook/engine/event) | Commands and events cross threads and are replayed. Values that cannot change are safe to share and easy to compare. Sealed hierarchies make every `switch` exhaustive. | [0007](docs/adr/0007-immutable-records-for-orders-and-events.md) |
| **State** | [`OrderState`](engine/src/main/java/dev/matchbook/engine/order/OrderState.java) | Illegal lifecycle moves (fill after cancel, cancel after fill) are a classic exchange bug. Each state allows only its own transitions; anything else throws. | [0008](docs/adr/0008-state-pattern-for-order-lifecycle.md) |
| **Single writer** | [`SymbolWorker`](engine/src/main/java/dev/matchbook/engine/runtime/SymbolWorker.java), [`MatchingEngine`](engine/src/main/java/dev/matchbook/engine/runtime/MatchingEngine.java) | A book is mutated by every order. One thread per symbol owns it, so matching code has no locks and cannot race. Even snapshots are tasks on that thread. | [0002](docs/adr/0002-single-writer-thread-per-symbol.md) |
| **Event sourcing** | [`Sequencer`](engine/src/main/java/dev/matchbook/engine/sequencer/Sequencer.java), [`FileCommandJournal`](engine/src/main/java/dev/matchbook/engine/journal/FileCommandJournal.java), [`EventSourcedBook`](engine/src/main/java/dev/matchbook/engine/replay/EventSourcedBook.java) | The book must survive a restart exactly. Commands are sequenced and journaled; replaying them rebuilds the same book, and the events alone rebuild it again. | [0003](docs/adr/0003-event-log-and-deterministic-replay.md) |
| **Chain of Responsibility** | `risk` (Phase 3) | Ordered pre-trade checks where the first failure stops the rest with a precise reason. | [0009](docs/adr/0009-chain-of-responsibility-for-risk.md) |
| **CQRS** | `query` (Phase 3) | Reads must never touch the engine's writer threads. | [0011](docs/adr/0011-cqrs-read-models.md) |

Patterns that were considered and left out are noted too. A sealed `switch`
would cover two order types, for example; [ADR 0005](docs/adr/0005-strategy-for-order-types-and-fees.md)
explains why Strategy was still chosen.

## Matching rules

The engine implements these rules, and each has a named test in
[`OrderBookTest`](engine/src/test/java/dev/matchbook/engine/matching/OrderBookTest.java):

1. Best price first; at the same price, oldest first.
2. Trades happen at the resting order's price.
3. A limit order's remainder rests (GTC) or is cancelled (IOC).
4. A market order never rests; whatever cannot fill is cancelled.
5. Self-trade prevention: if the next match is against the same account,
   matching stops and the incoming order's remainder is cancelled.
6. Prices and quantities are fixed-point `long`s that must sit on the
   instrument's tick and lot size. No `double`, no `BigDecimal`.
7. The engine is deterministic: time and ids come in on the command, so the
   same commands always produce the same events.

## How replay is proven

[`ReplayTest`](engine/src/test/java/dev/matchbook/engine/replay/ReplayTest.java)
runs 20 seeded random workloads. Each one is 5,000 orders and cancels over
three symbols, including partial fills, sweeps, IOC, market orders,
self-trades, bad prices and cancels by the wrong account. Each workload goes
through the live, multi-threaded engine, and then:

1. the file journal is replayed into a fresh engine, and each symbol's
   event stream and book must be identical;
2. the book is rebuilt from events alone by `EventSourcedBook`, which has no
   matching logic, and must also be identical.

The `Sequencer` refuses work when a queue is full *before* it assigns a
sequence number, so the journal never holds a command the live engine
dropped.

## Build and run

Requires JDK 25. Maven comes with the wrapper.

```sh
./mvnw verify                 # build and run all tests
./mvnw -pl engine test        # engine tests only, no Docker needed
```

## Layout

```
engine/src/main/java/dev/matchbook/engine/
  instrument/   Instrument, InstrumentRegistry         (Flyweight)
  order/        Order, WorkingOrder, OrderState        (records, State)
  command/      PlaceOrder, CancelOrder                (sealed records)
  event/        OrderAccepted, TradeExecuted, ...      (sealed records)
  matching/     OrderBook, PriceLevel, strategies      (Strategy)
  runtime/      MatchingEngine, SymbolWorker           (single writer)
  sequencer/    Sequencer, requests, Submission        (time and ids enter here)
  journal/      CommandJournal, file and memory impls  (append-only log)
  replay/       EventSourcedBook                       (rebuild from events)
docs/
  PLAN.md       phases and exit criteria
  adr/          architecture decision records
```

## Performance

No numbers yet. This section will only ever show results produced by a
committed benchmark or load test, with the hardware, JDK, command and date
used to get them.
