---
status: accepted
date: 2026-11-09
origin: user
---

# ADR-002 — Category INTERNAL for failures a retry cannot fix

## Context and Problem Statement

`isRetryable()` is derived from the `Category` and reaches the client in the error response (ADR-008). Server-side failures are of two kinds: transient ones, where a retry helps (lost database connection, overload), and ones a retry only repeats (bugs, misconfiguration, missing features). With one category for both, a client with automatic retries would trigger the same bug again.

## Considered Options

* A category `INTERNAL`, not retryable (chosen)
* Override `isRetryable()` per enum value
* Make `SYSTEM` not retryable
* Do not send `retryable` to clients

## Decision Outcome

`SYSTEM` is for transient infrastructure failures and is retryable. `INTERNAL` is for failures a retry cannot fix and is not. A `CoreError` with status 500 is always `INTERNAL`: a database that is briefly gone is `DATABASE_UNAVAILABLE` (503), every other database failure `INTERNAL_ERROR`. In the library, `CoreError.INTERNAL_ERROR`, `CoreError.CONFIGURATION_ERROR` and `SpringError.NOT_IMPLEMENTED` are `INTERNAL`, and so is every 5xx status without an error of its own. An unexpected exception is therefore never offered for a retry.

Unknown persistence failures and non-transient Spring data access failures are not retryable.
Spring transient data access failures and untranslated JPA lock timeouts, query timeouts and
pessimistic lock failures are retryable (503). Optimistic locking is always a non-retryable
409: the client must reload before trying again.

Rationale: the category separates errors by whether a retry makes sense, so `retryable` needs no special cases.

### Options not chosen

* **Override `isRetryable()` per enum value** — category and `retryable` could contradict each other, also in application enums.
* **Make `SYSTEM` not retryable** — wrong for transient failures.
* **Do not send `retryable` to clients** — hides the problem instead of solving it.

## Validation

* Classification: **implemented**
* Date: 2026-12-24
* `InternalCategoryTest.onlyTransientPersistenceFailuresInviteARetry` checks the serialized retry flag for Spring and JPA, including both optimistic locking exceptions and a missing transaction. `SpringErrorResolver` leaves unknown persistence failures unmapped, which is `INTERNAL_ERROR` unless the exception carries a status.
* Evidence: `Category.INTERNAL` in `guard4j-api/src/main/java/dev/guard4j/error/Category.java`; `CoreError`, `SpringError`, `HttpStatusError`; tests `InternalCategoryTest`, `ErrorInterfacesTest.internalCoreErrorsAreNotRetryable`, `Guard4jExceptionHandlerIT.shouldHandleGenericException`.
