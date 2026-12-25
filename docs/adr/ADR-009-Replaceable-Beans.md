---
status: accepted
date: 2026-05-14
origin: user
---

# ADR-009 — Resolver, logger and metrics are replaceable beans

## Context and Problem Statement

Applications want to change single parts of the error handling, such as the log format or the mapping of an exception, without rebuilding the rest.

## Considered Options

* One replaceable bean per responsibility (chosen)
* One exception handler to inherit from
* A replaceable bean for the response body too

## Decision Outcome

Three interfaces in `dev.guard4j.spring.api`, each with a default that backs off when the application registers a bean of its own:

| Interface | Responsibility | Default |
|---|---|---|
| `ErrorResolver` | exception → error | `SpringErrorResolver` |
| `ErrorLogger` | the log line | `LevelCategoryErrorLogger` |
| `ErrorMetrics` | the counter | `MicrometerErrorMetrics`, with a `MeterRegistry`; otherwise there is no bean and nothing is counted |

The error path itself (ADR-007) is not replaceable; it calls these beans and builds the response. The defaults are not API (ADR-022).

### Options not chosen

* **One exception handler to inherit from** — the application would depend on the internals of the handler, and the `/error` controller would need the same change again.
* **A replaceable bean for the response body** — the structure of the response is decided (ADR-008), so such a bean could only return the same `ErrorResponse`. An application that renders it differently registers a message converter (ADR-007).

## Validation

* Classification: **implemented**
* Date: 2026-12-25
* Evidence: the interfaces in `guard4j-spring/src/main/java/dev/guard4j/spring/api/`; the defaults with `@ConditionalOnMissingBean` in `Guard4jWebAutoConfiguration`; tests `MetricsBeansIT` and `ErrorPathTest.failingSpiBeansDoNotReplaceTheResponse` (which runs with beans of its own), `ValidationEntryPointsTest.theResolverOfTheApplicationDecidesOnEveryPath`.
