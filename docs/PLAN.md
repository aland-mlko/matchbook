# matchbook — plan

## Goal

A small but serious simulated exchange: a deterministic matching engine,
an event log that can rebuild it, pre-trade risk, a double-entry ledger,
CQRS read models, a live order book screen, and measured performance.
No real money. The point is to show architecture and design judgement.

## Architecture in one picture

```
            REST / WebSocket
                  │
             ┌────▼────┐
             │   api   │  Spring Boot 4: controllers, wiring, Kafka adapters
             └────┬────┘
                  │ PlaceOrder
             ┌────▼────┐   BalanceView port (implemented by api over ledger)
             │  risk   │◄──────────────────────────────┐
             └────┬────┘  chain of checks; reserves funds│
                  │ accepted command                     │
     ┌────────────▼────────────┐                         │
     │ engine (plain Java)     │                         │
     │ sequencer → per-symbol  │                         │
     │ writer thread → book    │                         │
     └────────────┬────────────┘                         │
                  │ events (records, sequenced)          │
           ┌──────▼──────┐  Kafka topic matchbook.events │
           │  event log  │  partition key = symbol       │
           └──┬───────┬──┘                               │
              │       │                                  │
        ┌─────▼──┐ ┌──▼─────┐                            │
        │ ledger │ │ query  │──► WebSocket price/book push
        │ (PG)   │ │ (PG)   │
        └────┬───┘ └────────┘
             └───────────────────────────────────────────┘
```

Write side: `api → risk → engine → event log`.
Read side: `event log → ledger, query → api (REST GET, WebSocket)`.

## Phases

Each phase ends with a green `./mvnw verify` and any new ADRs. A phase is "done" only when its exit criteria pass.

### Phase 0 — Plan ✅
- This plan and the decision records in `docs/adr`.

### Phase 1 — Limit and market orders, with unit tests ✅
- Maven multi-module skeleton (`engine`, `risk`, `ledger`, `query`, `api`),
  Maven wrapper, enforcer (JDK 25), ArchUnit rule "engine has no Spring".
- Domain: `Instrument` (flyweight registry), `Side`, prices and quantities as
  fixed-point `long`s, `Order` / commands / events as records.
- `OrderBook`: price levels (sorted map of price → `PriceLevel` in arrival order), price-time priority.
- Order types as Strategy: `LimitOrderStrategy` (rest remainder), `MarketOrderStrategy`
  (never rests; remainder cancelled), time-in-force GTC / IOC.
- Fee Strategy: maker/taker fee schedule, applied to each fill.
- Order lifecycle as State: New → PartiallyFilled → Filled / Cancelled / Rejected.
- Cancel order.
- **Exit:** unit tests cover: price-time priority, partial fills, sweep
  across levels, market order on empty book, IOC remainder, cancel of
  resting / filled / unknown order, self-trade rule (cancel taker remainder), fee maths.

### Phase 2 — Event log and replay ✅
- `Sequencer` stamps every command with a global sequence and timestamp
  (the only source of time and ids for the engine).
- One writer thread per symbol (`SymbolWorker`) fed by a bounded queue.
- `EventSink` / `CommandJournal` ports in `engine`; in-memory and
  file-based (append-only) implementations in `engine` for tests.
- `BookSnapshot` value: canonical, comparable view of a book.
- **Replay test:** run a generated command stream (seeded random, thousands
  of commands, several symbols), record journal + events; replay the journal
  into a fresh engine; assert identical `BookSnapshot`s and identical event
  stream. Also rebuild a book purely from events and compare.
- **Exit:** replay test green over many seeds; determinism rule enforced.

### Phase 3 — API, risk checks and ledger
- `docker-compose.yml`: Postgres, Kafka (KRaft), later Prometheus/Grafana.
- `risk`: chain — `SymbolTradable → OrderShapeValid (tick/lot/size) →
  PriceBand → MaxOrderNotional → SufficientBalance (reserve)`.
- `ledger`: accounts per user per asset, journal entries with lines that sum
  to zero, reservations (hold/release), settlement from `TradeExecuted`;
  Flyway migrations; idempotent consumption keyed by event sequence.
- `api`: REST `POST /orders`, `DELETE /orders/{id}`, `GET /orders/{id}`,
  `GET /accounts/me/balances`, `GET /books/{symbol}`; simple demo auth
  (API key per demo user); Problem Details for errors; Kafka producer for
  events, consumers for ledger and query.
- `query`: read models — order status, recent trades, top-of-book / depth.
- **Exit:** Testcontainers integration test: two users trade, balances move
  correctly, ledger trial balance is zero, read models match engine.

### Phase 4 — Live WebSocket prices and a small order book screen
- WebSocket endpoint pushes book depth deltas and trades per symbol
  (sequence numbers so clients detect gaps and re-snapshot).
- Small static screen served by `api`: depth ladder, last trades, order
  ticket. Plain HTML + JS, no framework build step.
- **Exit:** two browser tabs see each other's orders and trades live;
  gap-detection test.

### Phase 5 — Benchmarks, load tests, dashboards and CI
- `bench` module with JMH: matching throughput and latency per order type,
  book depth sensitivity.
- Load test against the running stack (Gatling or k6), end-to-end latency.
- Micrometer → Prometheus; Grafana dashboards provisioned from files
  (orders/s, match latency p50/p99, queue depth per symbol, consumer lag).
- GitHub Actions: build, test, Testcontainers, ArchUnit, publish JMH output.
- README: architecture, how to run, and **only measured numbers** with
  hardware, JDK, command and date.
- **Exit:** CI green; README numbers reproducible from committed commands.

## Out of scope

Real money, real market data, user registration / real auth, margin and
short selling, stop orders (possible stretch goal), multi-node engine
failover (discussed in an ADR as future work, not built).

## Resolved questions

1. Build: **Maven** (wrapper 3.9.12).
2. Self-trade prevention: **cancel the incoming order's remainder** when its
   next match is against the same account. Fills against other accounts that
   came earlier still happen. The resting order is untouched.
3. Load-test tool: **Gatling** (JVM, fits the stack). Decide for sure in Phase 5.
4. A **`bench`** module is added in Phase 5 so JMH stays out of `engine`.
