---
status: accepted
date: 2026-05-14
origin: user
---

# ADR-008 — Error response: the error as an object with all dimensions

## Context and Problem Statement

A client needs to know which error occurred, whether a retry makes sense and which fields were wrong. Applications can add classification dimensions of their own (ADR-001) and want to see them in the response.

## Considered Options

* An own format with the error as an object (chosen)
* RFC 7807 / RFC 9457 (`ProblemDetail`)
* A fixed set of fields: name, severity, category

## Decision Outcome

`ErrorResponse` has five fields:

| Field | Contents |
|---|---|
| `timestamp` | milliseconds since the epoch |
| `status` | the HTTP status |
| `error` | the error with all its dimensions: `name`, `code`, `message`, `httpStatus`, and, if it has them, `category`, `retryable`, `severity` and those the application adds |
| `data` | what the exception carries through `with(key, value)` |
| `fields` | for a failed validation: `code` (the constraint) and `path` of each violation, otherwise `null` |

Every public no-argument method of the error's interfaces becomes a field of `error`, so a new dimension appears without configuration. The rejected value of a field is never sent back: it can be a password. The request path is logged but not sent.

### Options not chosen

* **RFC 7807 / RFC 9457** — `type` and `title` repeat what `name` and `message` say, `instance` is the path the caller already knows, and the classification would end up in extension members anyway.
* **A fixed set of fields** — dimensions of the application would be missing.

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* Evidence: `ErrorResponse` and `ErrorDimensions` in `guard4j-spring/src/main/java/dev/guard4j/spring/error/`; tests `ErrorDimensionsTest`, `ValidationFieldsTest`, `Guard4jExceptionHandlerIT`.
