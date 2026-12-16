---
status: accepted
date: 2025-09-07
origin: joint
---

# ADR-018 — No direct export to metric and log backends

## Context and Problem Statement

Guard4j could send metrics and logs directly to backends such as VictoriaMetrics, VictoriaLogs or Loki, or leave that to the tools an application already has.

## Considered Options

* Micrometer and SLF4J only (chosen)
* Direct export to selected backends

## Decision Outcome

Guard4j writes metrics to Micrometer and logs to SLF4J, and nothing else. Metrics reach a backend through a Micrometer registry, logs through a shipper such as Vector or Fluent Bit. What Guard4j adds is the content: typed event fields and the request context in the MDC (ADR-015), which a JSON encoder writes as fields.

### Options not chosen

* **Direct export to selected backends** — duplicates Micrometer and the log shippers, and every backend would have to be maintained.

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* Evidence: `guard4j-spring/pom.xml` has Micrometer (optional) and SLF4J, and no client of a backend; the Prometheus registry is a test dependency.
