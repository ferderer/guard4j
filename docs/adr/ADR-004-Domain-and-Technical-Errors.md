---
status: accepted
date: 2026-06-14
origin: user
---

# ADR-004 — Domain errors per bounded context, technical errors platform-wide

## Context and Problem Statement

Errors can be defined once per application, per bounded context, or in the library. Error enums also tend to repeat the same list of interfaces, and the exception that throws them can accept any error or only the ones the application means.

## Considered Options

* Technical errors platform-wide, domain errors per bounded context, dimensions bundled in an interface of the application, an exception of the application that takes only that interface and `CoreError` (chosen)
* One global error enum per application
* `WebError` merged into `Guard4jError`
* An exception of the application that takes any `Guard4jError`, or an intersection type of the dimensions

## Decision Outcome

* **Technical errors** (timeouts, connection failures, HTTP, framework and security exceptions) are defined once: in the library (`CoreError`, `SpringError`) or in a shared module of the platform.
* **Domain errors** such as `ORDER_LIMIT_EXCEEDED` are defined in the bounded context they belong to. Only that context knows what they mean.
* An application **bundles the dimensions** it uses in one interface, so its enums name only that:

```java
public interface ShopError extends WebError, Categorizable, Severable {}

public enum OrderError implements ShopError { … }
```

* The application **throws one subclass of `Guard4jException`** with exactly four constructors: its interface and `CoreError`, each with and without a cause. Further subclasses exist only where code catches them by type. An engine or a library that needs no technical errors from `CoreError` leaves out those two constructors, as in `NegotexException(NegotexError)`.

```java
public class AppException extends Guard4jException {
    public AppException(ShopError error) { super(error); }
    public AppException(ShopError error, Throwable cause) { super(error, cause); }
    public AppException(CoreError error) { super(error); }
    public AppException(CoreError error, Throwable cause) { super(error, cause); }
}
```

Category and severity are the language that operations and monitoring share across all enums. An infrastructure error that acquires domain meaning is a design smell.

Rationale: composition in the application keeps the core minimal and free of HTTP. With the four constructors the application throws only its own errors and the technical ones from `CoreError`: an incomplete error, which without `WebError` would silently be a 500 without `data` and `fields` (ADR-001), and `SpringError`, which only the library detects, do not compile.

### Options not chosen

* **One global error enum per application** — grows without a clear owner and couples the bounded contexts.
* **`WebError` merged into `Guard4jError`** — every error would need an HTTP status (ADR-001).
* **An exception that takes any `Guard4jError`, or an intersection type** (`<E extends Enum<E> & WebError & Categorizable & Severable>`) — the first accepts an error without `WebError` and `SpringError`; the second lets `SpringError` through as well and repeats the list of interfaces that `ShopError` bundles.

## Validation

* Classification: **implemented**
* Date: 2026-12-25
* Evidence: `Guard4jError` without dimensions; `CoreError` (API) and `SpringError` (starter) as the technical errors. Domain errors, the bundling interface and the exception of the application are not part of Guard4j; `Guard4jException` has public constructors for any `Guard4jError` and final channels (`Guard4jExceptionTest.aSubclassUsesTheSameChannels`), so a subclass narrows what it accepts and changes nothing else. Shown in the Javadoc of `Guard4jException`, on guard4j.dev/errors and in rule 3 of `docs/guide/claude-md-block.md`.
