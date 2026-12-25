---
status: accepted
date: 2026-05-14
origin: user
---

# ADR-008 — Error response: the error as an object with what a client acts on

## Context and Problem Statement

A client needs to know which error occurred, whether a retry makes sense and which fields were wrong. Applications can add classification dimensions of their own (ADR-001) and want to see them in the response.

## Considered Options

* An own format with the error as an object (chosen)
* RFC 7807 / RFC 9457 (`ProblemDetail`)
* All dimensions of the error, also severity and HTTP status
* A fixed set of fields: name, category, retryable

## Decision Outcome

`ErrorResponse` has five fields:

| Field | Contents |
|---|---|
| `timestamp` | milliseconds since the epoch, as a JSON number |
| `status` | the HTTP status |
| `error` | what a client acts on: `name`, `code`, `message` and, if the error has them, `category`, `retryable` and the dimensions the application adds |
| `data` | what the exception exposes through `expose(key, value)` (ADR-020); `{}` if it exposes nothing |
| `fields` | for a failed validation: `code` (the constraint) and `path` of each violation, from Bean Validation or from the exception's `field(code, path)`; otherwise `[]` |

Every public no-argument method of the error's interfaces becomes a field of `error`, except `severity()` and `httpStatus()`, so a new dimension appears without configuration. The structure is fixed: there is no bean to replace it (ADR-009). The rejected value of a field is never sent back: it can be a password. The request path is logged but not sent. An error without an HTTP mapping is answered as a generic 500 with empty `data` and `fields`.

`data` is always an object and `fields` always an array, never `null`, on every path including `/error`: a client reads them without a null check. `timestamp` is a `long`, not a date type, so the application's Jackson settings for dates do not turn it into a string.

The `path` of a field names the value as the client sent it: `email`, `urls[0]`, `candidates[2].url`, `aiParts[key]`, `tags[]` for an element of a set, `[1].url` inside a list sent as the body, empty for a constraint on the whole object. Inside an object the path starts at the object, as Spring renders it for `@Valid` on a request body; a method parameter is named only if the violation concerns the parameter itself or its elements. The nodes Bean Validation adds for container elements (`<list element>`, `<map value>`, `<iterable element>`) do not appear. `FieldErrors.of(violations)` renders violations of an object the application validates itself the same way.

### Options not chosen

* **RFC 7807 / RFC 9457** — `type` and `title` repeat what `name` and `message` say, `instance` is the path the caller already knows, and the classification would end up in extension members anyway.
* **All dimensions** — the severity is the view of operations and would change for the client with `guard4j.level-overrides`; `httpStatus` repeats `status`.
* **A fixed set of fields** — dimensions of the application would be missing.

## Validation

* Classification: **implemented**
* Date: 2026-12-25
* Evidence: `ErrorResponse` and `FieldErrors` in `guard4j-spring/src/main/java/dev/guard4j/spring/api/`; `ErrorDimensions`, `Guard4jErrorHandling.processException` and `ValidationErrors` (the only extraction of `fields` from an exception) in `guard4j-spring/src/main/java/dev/guard4j/spring/internal/error/`; tests `ErrorDimensionsTest.containsWhatAClientActsOnButNeitherSeverityNorHttpStatus`, `ErrorDimensionsTest.includesApplicationDimensionsAndConstantBodies`, `ValidationFieldsTest`, `ValidationPathsTest`, `ValidationEntryPointsTest` (the same body on every entry point, no debug details for rejected input), `FieldErrorsTest`, `EmptyValuesIT` (`{}` and `[]` on every path), `Guard4jExceptionHandlerIT` (`data` from `expose`, `fields` from `field`, both empty in the fallback 500).
