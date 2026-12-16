---
status: accepted
date: 2026-06-14
origin: user
---

# ADR-004 — Domain errors per bounded context, technical errors platform-wide

## Context and Problem Statement

Errors can be defined once per application, per bounded context, or in the library. Error enums also tend to repeat the same list of interfaces.

## Considered Options

* Technical errors platform-wide, domain errors per bounded context, dimensions bundled in an interface of the application (chosen)
* One global error enum per application
* `WebError` merged into `Guard4jError`

## Decision Outcome

* **Technical errors** (timeouts, connection failures, HTTP, framework and security exceptions) are defined once: in the library (`CoreError`, `SpringError`) or in a shared module of the platform.
* **Domain errors** such as `ORDER_LIMIT_EXCEEDED` are defined in the bounded context they belong to. Only that context knows what they mean.
* An application **bundles the dimensions** it uses in one interface, so its enums name only that:

```java
public interface ShopError extends WebError, Categorizable, Severable {}

public enum OrderError implements ShopError { … }
```

Category and severity are the language that operations and monitoring share across all enums. An infrastructure error that acquires domain meaning is a design smell.

Rationale: composition in the application keeps the core minimal and free of HTTP.

### Options not chosen

* **One global error enum per application** — grows without a clear owner and couples the bounded contexts.
* **`WebError` merged into `Guard4jError`** — every error would need an HTTP status (ADR-001).

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* Evidence: `Guard4jError` without dimensions; `CoreError` (API) and `SpringError` (starter) as the technical errors. Domain errors and the bundling interface belong to the application and are not part of Guard4j.
