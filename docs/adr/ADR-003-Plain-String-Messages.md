---
status: accepted
date: 2025-09-07
origin: user
---

# ADR-003 — Error messages are plain strings, not translated

## Context and Problem Statement

Error messages could be keys into message bundles, resolved per locale in the backend, or plain text.

## Considered Options

* Default message as a plain string (chosen)
* A message type of its own with translation in the backend

## Decision Outcome

`message()` returns a plain default string that the error enum passes in its constructor. Guard4j does not translate. A client that needs translated texts uses `error.name` or `error.code` as the key; both are stable and part of the response (ADR-008).

Rationale: an application error enum stays a list of constants. The client knows the user's language and the place where the text appears, the backend does not.

### Options not chosen

* **A message type of its own with translation in the backend** — an indirection every application would carry, used by few.

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* Evidence: `String message()` in `guard4j-api/src/main/java/dev/guard4j/Guard4jError.java`; `CoreError` passes strings in its constructor.
