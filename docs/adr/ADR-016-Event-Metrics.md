---
status: accepted
date: 2026-11-24
origin: joint
---

# ADR-016 — Event metrics are opt-in per record component

## Context and Problem Statement

Every event increments the shared counter `<prefix>.events`. Some events should also be measured (latency per page type) or split by a field. Making every field a tag would turn IDs and paths into labels, and the number of series would have no bound.

## Considered Options

* Annotations on record components (chosen)
* Every record component becomes a tag
* A method on `ObservableEvent` that returns tags as a map
* An analytics sink in Guard4j

## Decision Outcome

Without annotations, an event is logged with all fields and counted in the shared counter. Two annotations give it meters of its own under `<prefix>.event.<event type>`:

* **`@MetricTag`** makes a component a tag. Only enums and booleans are allowed, so the set of values is known at compile time.
* **`@Measured`** records a component: a `Duration` as a timer, a number as a distribution summary.

Unmarked components stay in the log only. A mistake, such as a tag of an open type or two meters with the same exported name, costs the event its own meters and logs a warning. It never prevents logging or the shared counter. The rules are in [OBSERVABILITY.md](../../guard4j-spring/OBSERVABILITY.md).

**Analytics is out of scope.** Counts per entity, such as views per article, need durable storage and belong in the application's own store.

Rationale: cardinality is bounded by the structure of the application. Its finite set of event
classes determines the event types, never the data of an instance. Levels, enums and booleans
also have finite value sets. Use separate records for different types.

### Options not chosen

* **Every record component becomes a tag** — unbounded labels.
* **A method that returns tags as a map** — allows any value, and puts the keys into strings instead of the type (ADR-013).
* **An analytics sink** — retention, deduplication and privacy rules belong to the application.

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* `SpringObservabilityProcessor` derives types from classes; `MicrometerEventMetrics` keys claims by class alone. `EventMetersTest.eventDataCannotChangeTheType` checks both shared and dedicated meters; `PrometheusExportTest` checks separate read and write records.
* Evidence: `MetricTag` and `Measured` in `guard4j-api/src/main/java/dev/guard4j/`; `EventMeters` and `MicrometerEventMetrics` in the starter; tests `EventMetersTest`, `PrometheusExportTest` (against the real exporter), `SpringObservabilityProcessorTest.shouldLogTheEventWhenMetricsFail`.
