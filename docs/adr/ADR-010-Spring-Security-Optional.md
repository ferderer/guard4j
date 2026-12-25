---
status: accepted
date: 2025-09-06
origin: joint
---

# ADR-010 — Spring Security is optional

## Context and Problem Statement

The user ID in the logs and the handling of denied access need Spring Security, but not every application has it.

## Considered Options

* Optional dependency with `@ConditionalOnClass` (chosen)
* Access by reflection
* A starter of its own for applications with Spring Security

## Decision Outcome

The starter does not bring Spring Security. With it on the application's classpath, Guard4j does three things more:

* The user ID comes from the security context. Without Spring Security it comes from the MDC, or from a `UserIdSource` bean of the application.
* Access denied for an anonymous user is passed on to Spring Security, so its entry point answers (401 or a login page). For an authenticated user it is `CoreError.ACCESS_DENIED`.
* An expired JWT is told apart from an invalid one (ADR-011).

### Options not chosen

* **Access by reflection** — no check at compile time.
* **A starter of its own** — a second artifact for a few classes.

## Validation

* Classification: **implemented**
* Date: 2026-12-24
* Evidence: `spring-security-core` is optional in `guard4j-spring/pom.xml`; only `SecurityContextUserIdSource` and `Guard4jAccessDeniedHandler` reference it, behind `@ConditionalOnClass`. `spring-security-oauth2-jose` is optional too; only `JwtExpiry` references it, loaded after a `JwtValidationException`; tests `Guard4jAutoConfigurationIT.shouldStartWithoutSpringSecurity`, `SpringContextExtractorWithoutSecurityTest`, `ErrorPathTest.anonymousAccessDeniedIsLeftToSpringSecurity`.
