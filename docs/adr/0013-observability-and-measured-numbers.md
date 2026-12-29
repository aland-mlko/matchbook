# 0013 — Observability and the "measured numbers only" rule

Status: Accepted · Date: 2026-12-29

## Decision
- Micrometer metrics from `api`, `ledger`, `query`; the engine exposes plain
  counters/histograms through a small `EngineMetrics` port (no Micrometer in
  `engine`), adapted in `api`. Prometheus scrapes; Grafana dashboards are
  provisioned from JSON files in the repo.
- Performance claims: the README publishes only numbers produced by committed
  JMH benchmarks or load tests, each with hardware, OS, JDK, JVM flags, the
  exact command and the date. No estimates, no "should handle X".

## Consequences
+ Claims are reproducible and reviewers can check them.
− Numbers from a laptop are modest and noisy; we report them honestly
  (with p50/p99 and error) rather than tune for a headline.
