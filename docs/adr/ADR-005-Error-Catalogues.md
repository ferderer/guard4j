---
status: accepted
date: 2026-12-13
origin: user
---

# ADR-005 — CoreError and SpringError are split by meaning

## Context and Problem Statement

`error.name` is part of the API of every application that uses Guard4j: clients and alerts depend on it. The library brings errors of its own, some with a meaning in any application, some that exist only through Spring or HTTP.

## Considered Options

* Two catalogues, split by meaning, no name in both (chosen)
* Two catalogues, split by where the error is detected
* One catalogue in the API

## Decision Outcome

* `CoreError` holds what has a meaning beyond the framework, also when the library detects it itself. A denied access is `CoreError.ACCESS_DENIED`, whoever raised it.
* `SpringError` holds only what exists through Spring or the HTTP protocol, such as `METHOD_NOT_ALLOWED`.
* Where a Spring exception means what a `CoreError` value means, it maps to that value.
* Values a client need not tell apart are one value. The log line names the exception.
* Adding a value later is allowed, removing one is not.

### Options not chosen

* **Split by where the error is detected** — the same name would appear in both catalogues, with diverging severity.
* **One catalogue in the API** — the API module knows no framework.

### Consequences

* `ErrorResolver.resolve` returns a `WebError`. `SpringErrorResolver` is the single default mapping,
  including exceptions that carry their own status. `DATABASE_UNAVAILABLE` is framework-independent
  and belongs to `CoreError`. Domain errors such as `INSUFFICIENT_FUNDS` belong to the application.
* A missing route (`ENDPOINT_NOT_FOUND`) and missing data (`RESOURCE_NOT_FOUND`) are different errors: a client can read the first as "not available on this server". A 404 of a `ResponseStatusException` or `@ResponseStatus` is the second; a 404 sent without an exception is the first.

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* `SpringErrorResolver.resolve` implements the web-only SPI; `SpringErrorIT` exercises that path for mapped exceptions and application statuses. `CoreError` owns `DATABASE_UNAVAILABLE`; neither catalogue defines payment-specific `INSUFFICIENT_FUNDS`.
* Evidence: `CoreError`; `SpringError.byClassName` and `forStatus` in `guard4j-spring/src/main/java/dev/guard4j/spring/error/SpringError.java`; tests `SpringErrorIT.missingRouteAndMissingDataAreDifferentErrors`, `SpringHttpContractIT.aNotFoundOfTheApplicationIsNotAMissingEndpoint`.
