---
status: accepted
date: 2026-12-13
origin: user
---

# ADR-015 — The framework adapter supplies the request context

## Context and Problem Statement

Log lines need the context of the request: trace ID, user ID, correlation ID. Where it comes from depends on the framework.

## Considered Options

* The adapter puts the context into the MDC for the whole request (chosen)
* Events read the context themselves, from static holders in the API
* The application passes the context with each event

## Decision Outcome

The API defines the SPI for the context, the adapters supply it: `ContextExtractor` in `guard4j-api` names no framework, so the adapters for other frameworks implement the same interface. The Spring starter puts the context into the MDC as `traceId`, `userId` and `correlationId`, for the whole request. So every log line carries it, not only those of Guard4j. Further values are configured with `guard4j.observability.context.custom-fields`.

* A value that is already in the MDC is never overwritten, so the trace of Micrometer Tracing stays.
* `userId` never comes from a request header by default: the client could claim to be anyone.

### Options not chosen

* **Events read the context themselves** — hidden dependencies on thread-locals, and events that are hard to test.
* **The application passes the context** — repeats the same values in every call.

## Validation

* Classification: **implemented**
* Date: 2026-12-24
* Evidence: `ContextExtractor` in `guard4j-api/src/main/java/dev/guard4j/observability/` is an interface only; `SpringContextExtractor` and `ContextMdcFilter` in the starter; tests `ContextMdcFilterTest.valuesAlreadyInTheMdcStay`, `ContextMdcFilterTest.theClientCannotNameTheUser`.
