---
status: accepted
date: 2026-05-14
origin: user
---

# ADR-009 — Resolver, serializer, logger and metrics are replaceable beans

## Context and Problem Statement

Applications want to change single parts of the error handling, such as the log format or the mapping of an exception, without rebuilding the rest.

## Considered Options

* One replaceable bean per responsibility (chosen)
* One exception handler to inherit from

## Decision Outcome

Four interfaces in `dev.guard4j.spring.api`, each with a default that backs off when the application registers a bean of its own:

| Interface | Responsibility | Default |
|---|---|---|
| `ErrorResolver` | exception → error | `SpringErrorResolver` |
| `ErrorSerializer` | error → response body | `DefaultErrorSerializer` |
| `ErrorLogger` | the log line | `LevelCategoryErrorLogger` |
| `ErrorMetrics` | the counter | `MicrometerErrorMetrics`, with a `MeterRegistry` |

The error path itself (ADR-007) is not replaceable; it only calls these beans.

### Options not chosen

* **One exception handler to inherit from** — the application would depend on the internals of the handler, and the `/error` controller would need the same change again.

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* Evidence: the interfaces in `guard4j-spring/src/main/java/dev/guard4j/spring/api/`; the defaults with `@ConditionalOnMissingBean` in `Guard4jWebAutoConfiguration`; test `ErrorPathTest.failingSpiBeansDoNotReplaceTheResponse` runs with beans of its own.
