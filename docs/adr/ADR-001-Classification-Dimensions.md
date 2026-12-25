---
status: accepted
date: 2026-04-16
origin: user
---

# ADR-001 — One interface per classification dimension

## Context and Problem Statement

Not every error needs every classification: a batch job has no HTTP status, an internal validation error may need no severity. One error type with all dimensions as fields leads to fields that stay empty for many errors.

## Considered Options

* One interface per classification dimension (chosen)
* One error type with all dimensions as fields
* HTTP status as part of the core interface

## Decision Outcome

The core interface `Guard4jError` has only `name()`, `message()` and the derived `code()`. Each dimension is an interface of its own in `dev.guard4j.error`:

* `WebError` extends `Guard4jError` with `httpStatus()`, using the framework-agnostic record `HttpStatus(int value)`. It is not an enum, because `/error` passes on any status (ADR-007).
* `Categorizable` has `category()`; `isRetryable()` is derived from the category (ADR-002).
* `Severable` has `severity()`, from `TRACE` to `FATAL`, for logging and alerting.

An error enum implements only the dimensions it needs, typically `WebError, Categorizable, Severable`. Handlers, loggers and metrics check each dimension with `instanceof`. An error that is not a `WebError` is answered as `CoreError.INTERNAL_ERROR`, without the exception's data, because nobody decided that it may reach a client.

Rationale: the dimensions combine freely, no field stays empty, and applications can add their own dimensions (ADR-008). The accessors have no get prefix, so enums and records satisfy the interfaces directly.

### Options not chosen

* **One error type with all dimensions as fields** — fields stay empty for many errors, and every new dimension changes every error.
* **HTTP status as part of the core interface** — errors outside the web would need a status that means nothing.

## Validation

* Classification: **implemented**
* Date: 2026-12-24
* Evidence: `Guard4jError`; `WebError`, `Categorizable`, `Severable` in `guard4j-api/src/main/java/dev/guard4j/error/`; `Guard4jErrorHandling.processException`; tests `LevelCategoryErrorLoggerTest.logsErrorThatIsNotSeverable`, `Guard4jExceptionHandlerIT.shouldFallBackTo500ForErrorWithoutHttpMapping`.
