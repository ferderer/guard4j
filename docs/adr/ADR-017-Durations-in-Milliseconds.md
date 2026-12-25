---
status: accepted
date: 2026-11-25
origin: user
---

# ADR-017 — Durations are logged in milliseconds

## Context and Problem Statement

A `Duration` field of an event, logged as it is, comes out as ISO 8601: `duration=PT0.0719925S`. That is hard to read in a log line and hard to compare in a log store.

## Considered Options

* Milliseconds with the unit in the value (chosen)
* A plain number with the unit in the field name (`duration_ms`)
* The application declares the field as `long` milliseconds

## Decision Outcome

A `Duration` is logged in milliseconds with the unit, at most three decimals and no trailing zeros: `71.993ms`, `2ms`, `90000ms`. The message and the MDC carry the same value. A duration too long for `long` nanoseconds (about 292 years) keeps its ISO form.

### Options not chosen

* **A plain number with the unit in the field name** — the field would have another name in the log than in the record.
* **`long` milliseconds in the application** — loses the type that `@Measured` needs for a timer (ADR-016).

## Validation

* Classification: **implemented**
* Date: 2026-12-24
* Evidence: `EventFields.millis` in `guard4j-spring/src/main/java/dev/guard4j/spring/internal/observability/EventFields.java`; tests `SpringObservabilityProcessorTest.shouldLogDurationsInMilliseconds`, `SpringObservabilityProcessorTest.shouldFormatDurationsInMillisecondsWithAtMostThreeDecimals`.
