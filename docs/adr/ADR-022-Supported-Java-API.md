---
status: accepted
date: 2026-12-25
origin: user
---

# ADR-022 — The supported Java API and the operational contract

## Context and Problem Statement

Java's `public` says that a class is reachable from another package, not that an application may build on it. The starter has public classes only because its auto-configuration and its handlers are in different packages. An application has to know which types a minor release keeps. Its operation depends on more than types: alerts, dashboards, log pipelines and configuration files name errors, meters, loggers and properties, and no compiler reports when one of them changes.

## Considered Options

* A list of supported packages and of the names that operation relies on (chosen)
* Everything that is `public`
* Java modules (`module-info.java`)

## Decision Outcome

These packages are the supported Java API. Adding to them is allowed; changing or removing a public type or member is a breaking change and needs a major version:

| Package | Module |
|---|---|
| `dev.guard4j` | `guard4j-api` |
| `dev.guard4j.error` | `guard4j-api` |
| `dev.guard4j.emitter` | `guard4j-api` |
| `dev.guard4j.observability` | `guard4j-api` |
| `dev.guard4j.spring.api` | `guard4j-spring-boot-starter` |
| `dev.guard4j.spring.error` (`SpringError`) | `guard4j-spring-boot-starter` |
| `dev.guard4j.archunit` | `guard4j-archunit` |

A package does not include its subpackages. Every other package, such as `dev.guard4j.spring.autoconfigure` and `dev.guard4j.spring.internal`, is not API and can change in any version, whatever is `public` there.

`SpringError` is in the list because an `ErrorResolver` of the application may return its values.

**The operational contract** has the same rule: adding is allowed, changing or removing is a breaking change.

| Part | What is fixed |
|---|---|
| Error names | `error.name` of every value of `CoreError` and `SpringError`, and `HTTP_<status>` (ADR-005) |
| Logger of the error line | `dev.guard4j.errors`, whatever class writes the line |
| Meters | the names and tag keys of `guard4j.events` and `guard4j.http.errors`, and how the names and tags of `guard4j.event.*` follow from the event class (ADR-016, ADR-021) |
| MDC keys | `traceId`, `userId`, `correlationId`, `guard4j.event.type`, `guard4j.event.data.<field>` (ADR-015) |
| Properties | the names, value types and defaults of `guard4j.*` |

The structure of the response body is fixed by ADR-008. Event lines are logged under the name of the emitting class, which belongs to the application.

### Options not chosen

* **Everything that is `public`** — the handlers, the default beans and the auto-configuration would be fixed, although an application replaces them through the interfaces in `dev.guard4j.spring.api` (ADR-009).
* **A logger named after its class** — the class is internal, so moving it would silently switch off level settings and filters of applications.
* **Java modules** — they would enforce the list only for applications on the module path; Spring Boot applications run on the class path.

## Validation

* Classification: **implemented**
* Date: 2026-12-25
* Evidence: the packages in `guard4j-api/src/main/java/dev/guard4j/`, `guard4j-spring/src/main/java/dev/guard4j/spring/api/` and `error/`, and `guard4j-archunit/src/main/java/dev/guard4j/archunit/`; the bean methods in `Guard4jAutoConfiguration` and `Guard4jWebAutoConfiguration` are package-private; section "Supported API" in `README.md`; tests `LevelCategoryErrorLoggerTest.theErrorLineHasAFixedLoggerName`, `MetricNamesIT`, `Guard4jPropertiesTest`.
