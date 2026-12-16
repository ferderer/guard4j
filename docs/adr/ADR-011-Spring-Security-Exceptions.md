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

Error enums of the application keep only what Spring Security does not know, such as `EMAIL_TAKEN`.

### Options not chosen

* **One error per exception class** — a client cannot act on the difference, and the response would reveal the state of an account.
* **Leave the mapping to the application** — every application would write the same one.

### Consequences

* The mapping goes by class name, so none of the Spring Security modules has to be on the classpath.

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* Evidence: `SpringError.byClassName`; `SpringErrorSecurityMappingTest` checks that all 52 concrete exceptions of Spring Security 7.0 are mapped and that every mapped name exists, and `accountStatesAreNotToldApartFromWrongCredentials` in the same class.
