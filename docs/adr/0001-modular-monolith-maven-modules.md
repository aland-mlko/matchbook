# 0001 — Modular monolith with Maven modules

Status: Accepted · Date: 2026-12-29

## Context
The project must show clear boundaries (engine, risk, ledger, api, query)
without the operational cost of many deployables. One person runs it on a laptop.

## Decision
One deployable Spring Boot app (`api`) built from Maven modules. Module
boundaries are enforced at build time (Maven dependencies) and by ArchUnit
rules. Dependencies point one way: `api → {risk, ledger, query} → engine`.
Risk reads balances through a `BalanceView` port it defines; `api`
implements it over `ledger`, so `risk` and `ledger` stay independent.

## Consequences
+ Boundaries are real (a forbidden import fails the build) and cheap to run.
+ Kafka between the write and read sides means modules could later be split
  into services without changing their code.
− In-process calls hide network failure modes a distributed design would face;
  ADRs call those out where relevant.

## Alternatives
- Microservices per module: more moving parts than the domain needs.
- Single module with packages: boundaries would only be a convention.
- Gradle: fine too; Maven chosen because it is installed and widely read.
