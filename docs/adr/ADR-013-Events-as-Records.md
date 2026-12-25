---
status: accepted
date: 2025-09-07
origin: user
---

# ADR-013 — Events are plain records

## Context and Problem Statement

An event should be defined and emitted in one line each, with typed fields that hold only its own data.

## Considered Options

* A record per event, created by its constructor (chosen)
* A fluent builder
* A generic event with a `Map<String, Object>`
* A configuration object per event for severity and metrics

## Decision Outcome

An event is a record that implements `ObservableEvent`:

```java
record OrderPlaced(String orderId, BigDecimal amount) implements ObservableEvent {}
```

The processor derives the type from the class name in kebab-case (`order-placed`). Use a separate record per type. `metric()` is the amount added to the event counter (default 1, 0 for no meter). Time and level come from the log line. The severity comes from the emitter call (ADR-012).

Rationale: the record components are the single definition of an event. They become the fields of the log line and, when annotated, of the metrics (ADR-016).

### Options not chosen

* **A fluent builder** — too long for something emitted in one line.
* **A generic event with a map** — no type safety, keys as strings.
* **A configuration object per event** — repeats what the emitter call and the defaults already say.

## Validation

* Classification: **implemented**
* Date: 2026-12-24
* Evidence: `guard4j-api/src/main/java/dev/guard4j/ObservableEvent.java`; tests `SpringObservabilityProcessorTest.shouldLogTheFieldsOfARecordEvent`, `SpringObservabilityProcessorTest.shouldUseEventMetricValue`, `SpringObservabilityProcessorTest.shouldRegisterNoMeterForMetricZeroOrNegative`.
