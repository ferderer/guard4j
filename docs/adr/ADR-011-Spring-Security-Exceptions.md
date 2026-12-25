---
status: accepted
date: 2026-06-01
origin: joint
---

# ADR-011 — Spring Security exceptions map to grouped errors

## Context and Problem Statement

Spring Security throws several dozen exception classes. Applications should get structured errors for them without a mapping of their own, and the response must not tell an attacker anything about an account.

## Considered Options

* Map all exceptions to a few errors (chosen)
* One error per exception class
* Leave the mapping to the application

## Decision Outcome

The starter maps every exception of Spring Security to a small set of errors: `INVALID_CREDENTIALS`, `AUTHENTICATION_REQUIRED`, `TOKEN_EXPIRED`, `ACCESS_DENIED`, `CONFIGURATION_ERROR`, `INTERNAL_ERROR` and, for ACLs, `RESOURCE_NOT_FOUND`, `RESOURCE_ALREADY_EXISTS` and `RESOURCE_CONFLICT` from `CoreError`; `CREDENTIALS_EXPIRED`, `COMPROMISED_PASSWORD`, `CSRF_ERROR`, `BAD_REQUEST` and `PASSWORD_POLICY` from `SpringError`. A subclass maps like its parent.

**Unknown users and locked, disabled or expired accounts answer `INVALID_CREDENTIALS`, like a wrong password**, so users cannot be enumerated. An application that wants to show the state of an account replaces the `ErrorResolver` (ADR-009).

**`TOKEN_EXPIRED` means that a JWT failed validation for no other reason than its expiry.** Every other rejected token, such as one with a wrong signature, is `INVALID_CREDENTIALS`. A client answers the first with a refresh and the second with a new login. Spring Security has the same error code, `invalid_token`, for both; only the description of the validation error names the expiry. Guard4j compares that text, and any text it does not know counts as invalid, so a change in Spring Security costs a needless login, never a loop of refreshes. Opaque tokens, one-time tokens and nonces do not say reliably why they were rejected and are always `INVALID_CREDENTIALS`.

**Dependency.** `spring-security-oauth2-jose` is an optional, provided dependency of the starter. What for: reading the validation errors of a `JwtValidationException`. What it costs: nothing at runtime; an application that has no JWTs does not get it. Why not an existing dependency: the class is only there, and reflection has no check at compile time (ADR-010).

Error enums of the application keep only what Spring Security does not know, such as `EMAIL_TAKEN`.

### Options not chosen

* **One error per exception class** — a client cannot act on the difference, and the response would reveal the state of an account.
* **Leave the mapping to the application** — every application would write the same one.

### Consequences

* The mapping goes by class name, so none of the Spring Security modules has to be on the classpath.
* Spring Security's own entry point answers a rejected bearer token with 401 and no body, without asking Guard4j. The names above reach the client when the application's entry point passes the exception to Spring MVC.
* A `JwtValidator` of the application that rejects an expired token with a text of its own leads to `INVALID_CREDENTIALS`.

## Validation

* Classification: **implemented**
* Date: 2026-12-25
* Evidence: `SpringErrorResolver`, `JwtExpiry`; `JwtErrorTest` runs the real decoder and validators for an expired token, a wrong signature and an expired token with another fault; `ExceptionMappingTest` checks name, status and `retryable` for the concrete exceptions of Spring Security and finds every subclass of `AuthenticationException` and `AccessDeniedException` on the classpath, so a new one does not go unnoticed; `SpringErrorSecurityMappingTest.accountStatesAreNotToldApartFromWrongCredentials`.
