---
status: accepted
date: 2025-09-06
origin: joint
---

# ADR-006 — Active by default, controlled by guard4j.enabled

## Context and Problem Statement

Error handling should work as soon as the starter is on the classpath, and an application must be able to switch it off or take precedence over it.

## Considered Options

* Property `guard4j.enabled`, default `true` (chosen)
* `@ConditionalOnMissingBean` on the handler
* An annotation `@EnableGuard4j`

## Decision Outcome

The auto-configuration is active unless `guard4j.enabled=false`. The application needs no annotation and no exclude.

An application that wants its own exception handlers to go first has two ways: a higher `guard4j.web.handler-order` (default `-100`) places Guard4j after its own advice, and `guard4j.web.handle-spring-exceptions=false` leaves every exception but Guard4j's own and the validation exceptions to it.

Rationale: one explicit switch that works the same in every application.

### Options not chosen

* **`@ConditionalOnMissingBean` on the handler** — Spring Boot always brings error handling of its own, and an application can have several advices; "missing" says nothing here.
* **`@EnableGuard4j`** — an extra step for what everybody who adds the starter wants.

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* Evidence: `@ConditionalOnProperty` on `Guard4jAutoConfiguration`; tests `Guard4jAutoConfigurationIT.shouldNotAutoConfigureGuard4jWhenDisabled`, `WebHandlerPropertiesIT.applicationAdviceWithHigherPrecedenceHandlesFirst`, `WebHandlerPropertiesIT.applicationAdviceGetsOtherExceptions`.
