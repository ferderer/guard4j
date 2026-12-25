---
status: accepted
date: 2026-12-13
origin: user
---

# ADR-014 — One log line and one counter per error

## Context and Problem Statement

A handled error could also be published as an event. It would then be logged twice and counted twice, with the information spread over two lines.

## Considered Options

* One log line and one counter (chosen)
* An additional event per error

## Decision Outcome

A handled error is one line of the `ErrorLogger` and one count of `guard4j.http.errors` with the tags `error`, `status` and `category`. The default `ErrorLogger` writes to the logger `dev.guard4j.errors` (ADR-022). It is not an event; events are for what happens in the business.

The line has the status, the error name, method and path, and the type of the exception, because grouped errors (ADR-005) would otherwise hide the cause. What a `Guard4jException` exposes and its log context (ADR-020) follow as `key=value`, at every level. The exception's message is logged only for server-side errors: messages of client errors can repeat what the client sent. The request context is in the MDC (ADR-015).

### Options not chosen

* **An additional event per error** — double log volume, and two counters that look as if they measured different things.

### Consequences

* The counter has no `level` tag. `guard4j.level-overrides` changes only the log line.

## Validation

* Classification: **implemented**
* Date: 2026-12-25
* Evidence: `Guard4jErrorHandling.report`; `LevelCategoryErrorLogger`; `MicrometerErrorMetrics`; tests `ErrorReportingIT.oneLineAndOneCounter`, `LevelCategoryErrorLoggerTest.everyLineNamesTheExceptionTypeButNotItsMessage`, `LevelCategoryErrorLoggerTest.everyLevelAppendsExposedAndLogContext`, `Guard4jExceptionHandlerIT.logContextGoesToTheLogLineOnly`, `MicrometerErrorMetricsTest`.
