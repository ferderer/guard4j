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
* Invalid input is one value, `VALIDATION_FAILED`; which field and which constraint is in `fields` (ADR-008).
* Adding a value later is allowed, removing one is not.

An HTTP status without a mapped exception comes from `sendError`, from Spring's `ErrorResponse` or from `@ResponseStatus`. **It becomes a `CoreError` if exactly one value has the general meaning of the status.** Otherwise it becomes the `SpringError` for the status itself, as for the exception of the same meaning, and without one it stays `HTTP_<status>`:

| Status | Error | Why |
|---|---|---|
| 400 | `SpringError.BAD_REQUEST` | no `CoreError` |
| 401 | `CoreError.AUTHENTICATION_REQUIRED` | `INVALID_CREDENTIALS` and `TOKEN_EXPIRED` are special cases |
| 403 | `CoreError.ACCESS_DENIED` | |
| 404 | `CoreError.RESOURCE_NOT_FOUND` | |
| 405, 406, 413, 415 | `SpringError.METHOD_NOT_ALLOWED`, `NOT_ACCEPTABLE`, `PAYLOAD_TOO_LARGE`, `UNSUPPORTED_MEDIA_TYPE` | no `CoreError`, HTTP only |
| 409 | `CoreError.RESOURCE_CONFLICT` | `RESOURCE_ALREADY_EXISTS` is a special case |
| 410 | `CoreError.RESOURCE_GONE` | |
| 422 | `HTTP_422` | three candidates, none general: `VALIDATION_FAILED`, `BUSINESS_RULE_VIOLATION`, `OPERATION_NOT_ALLOWED` |
| 429 | `CoreError.RATE_LIMIT_EXCEEDED` | `QUOTA_EXCEEDED` is a special case |
| 500 | `CoreError.INTERNAL_ERROR` | `CONFIGURATION_ERROR` is a special case |
| 501 | `SpringError.NOT_IMPLEMENTED` | no `CoreError` |
| 502 | `CoreError.EXTERNAL_SERVICE_ERROR` | |
| 503 | `SpringError.SERVICE_UNAVAILABLE` | `DATABASE_UNAVAILABLE` and `EXTERNAL_SERVICE_UNAVAILABLE` both name a cause, neither is general |
| 504 | `CoreError.EXTERNAL_SERVICE_TIMEOUT` | |
| any other | `HTTP_<status>` | |

### Options not chosen

* **Split by where the error is detected** — the same name would appear in both catalogues, with diverging severity.
* **One catalogue in the API** — the API module knows no framework.

### Consequences

* `ErrorResolver.resolve` returns a `WebError`. `SpringErrorResolver` is the single default mapping,
  including exceptions that carry their own status. `DATABASE_UNAVAILABLE` is framework-independent
  and belongs to `CoreError`. Domain errors such as `INSUFFICIENT_FUNDS` belong to the application.
* A missing route (`ENDPOINT_NOT_FOUND`) and missing data (`RESOURCE_NOT_FOUND`) are different errors: a client can read the first as "not available on this server". The first needs proof, Spring's exception for a missing route; any other 404 is the second.

## Validation

* Classification: **implemented**
* Date: 2026-12-24
* `SpringErrorResolver.resolve` implements the web-only SPI; `SpringErrorIT` exercises that path for mapped exceptions and application statuses. `CoreError` owns `DATABASE_UNAVAILABLE`; neither catalogue defines payment-specific `INSUFFICIENT_FUNDS`.
* Evidence: `CoreError`; `SpringError`; the mapping by class name and `forStatus` in `guard4j-spring/src/main/java/dev/guard4j/spring/internal/error/SpringErrorResolver.java`; tests `StatusWithoutExceptionTest` (the table), `SpringErrorIT.missingRouteAndMissingDataAreDifferentErrors`, `SpringHttpContractIT.aNotFoundOfTheApplicationIsNotAMissingEndpoint`.
