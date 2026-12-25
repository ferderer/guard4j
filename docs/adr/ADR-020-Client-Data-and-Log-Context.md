---
status: accepted
date: 2026-12-21
origin: joint
---

# ADR-020 — Client data and log context are separate channels

## Context and Problem Statement

`Guard4jException` had one channel for context, `with(String, Object)`, and everything in it went to the client as `data`. Internal context had no other place, so it went there too. Audits of two applications (13 and 95 calls) found exception messages in `data`, one of them behind a hand-written redaction of confidential values; the configured name of a claim, the HTTP status of an upstream system and Git refs; the request URI, which ADR-008 keeps internal; and validation fields in `data`, because an application could not fill `fields`. They also found structured data the client needs: lists of findings that the UI shows.

## Considered Options

* Two channels with restricted types for the client, and rules checked by ArchUnit (chosen)
* A typed payload per error
* `with()` as before, checked only by ArchUnit

## Decision Outcome

An error is thrown as `Guard4jException` or as a subclass of it, such as an `AppException` of the application. The channels are final: a subclass adds constructors, but no other way to the client or the log. `Guard4jException` has two channels and a way to fill `fields`:

| Method | Goes to |
|---|---|
| `expose(key, value)` | the client, as `data` |
| `log(key, value)` | only the error's log line |
| `field(code, path)` | the client, as the top-level `fields`, as for `@Valid` |

`expose` has overloads for `String`, `Number`, `Boolean`, `Enum`, `Record` and `Collection<?>`. There is no `expose(String, Object)`, so entities, exceptions and maps do not compile. Records stay allowed because findings that a UI shows are structured; what a record contains is not checked, that is for review. A collection is checked when it is passed, because erasure allows no overloads for lists of records and lists of strings: an element that is not one of the types above or null throws `IllegalArgumentException`. Both channels keep the order of the calls, so do the response and the log line.

The `ErrorLogger` appends both channels as `key=value` to the one line of the error (ADR-014). For an error without an HTTP mapping the fallback 500 sends neither `data` nor `fields`.

A cause reaches the log and never the client: when an error of the category `SYSTEM`, `INTERNAL` or `EXTERNAL`, or without a category, is logged at `ERROR`, the stack trace with the messages of the whole chain. The rule for passing a cause therefore does not depend on the error's severity in the code: `guard4j.level-overrides` can raise any of these to `ERROR` without a change to the code. Code whose exceptions can carry confidential data, such as answers or inputs of an AI, parsed user content or decrypted values, passes no cause and logs a fixed reason instead. `toString()` of the exception shows only the error and its message, because anything can print an exception, also outside Guard4j; the context belongs to the error's log line alone.

The rules for applications are written once, in German like the guide, as a block for the application's `CLAUDE.md` ([`docs/guide/claude-md-block.md`](../guide/claude-md-block.md)). The rules that a class file shows are checked by `Guard4jRules` in the module `dev.guard4j:guard4j-archunit`, which an application adds in test scope:

| Rule | Checks |
|---|---|
| `ERRORS_ARE_ENUMS` | classes that implement `Guard4jError` (not interfaces) are enums named `*Error` |
| `ONLY_GUARD4J_EXCEPTION` | an exception with a field of a `Guard4jError` type extends `Guard4jException` |
| `NO_EXCEPTION_MESSAGE_EXPOSED` | no method that calls `expose` calls `getMessage`, `getLocalizedMessage` or `getOriginalMessage` on a `Throwable` (a heuristic; a lambda counts for its method) |
| `noCauseIn(packages)` | there, no `Guard4jException` gets a cause, neither through a constructor nor through `initCause` (forbidden on every `Throwable`), and no method that calls `log` calls one of these message methods |

**Dependency.** `guard4j-archunit` depends on `guard4j-api` and ArchUnit (`com.tngtech.archunit:archunit`). What for: rules over the bytecode of an application, which is how its tests can see calls, constructors and fields across all classes. What it costs: a test-scope dependency for the applications that want the rules, none for the others; the version follows ArchUnit's releases. Why not the JDK or an existing dependency: reflection does not see method calls, and the other modules have no bytecode analysis. A module of its own keeps ArchUnit out of `guard4j-api`, which has no runtime dependencies, and out of the starter.

### Options not chosen

* **A typed payload per error** (a sealed payload interface, `TypedWebError<D>`) — a sealed interface in `guard4j-api` cannot permit records of an application; an enum has one type argument for all its constants; a record component of type `String` takes `e.getMessage()` as willingly as `with()` did. It also makes the exception generic, which Java forbids for a `Throwable`.
* **`with()` as before, checked only by ArchUnit** — ArchUnit does not see the types of the arguments at a call site, so it could not keep entities or maps out of `data`.

### Consequences

* `with()` and `data()` are removed; every call is now a decision between client and log.
* `FieldError` is part of `guard4j-api` (`dev.guard4j.error.FieldError`).
* `NO_EXCEPTION_MESSAGE_EXPOSED` and `noCauseIn` do not follow values: a message that reaches `expose` or `log` through another method passes, and a method that exposes something and uses a message for another purpose fails.

## Validation

* Classification: **implemented**
* Date: 2026-12-25
* Evidence: `Guard4jException`, `FieldError` in `guard4j-api/src/main/java/dev/guard4j/error/`; `Guard4jErrorHandling.processException`, `LevelCategoryErrorLogger`; `Guard4jRules` in `guard4j-archunit`; tests `Guard4jExceptionTest` (`aSubclassUsesTheSameChannels`), `Guard4jExceptionHandlerIT` (`exposedRecordsAndListsReachTheClient`, `logContextGoesToTheLogLineOnly`, `fieldsFillTheTopLevelFields`, `disallowedElementFailsWhereExposeIsCalled`, `shouldFallBackTo500ForErrorWithoutHttpMapping`), `LevelCategoryErrorLoggerTest.everyLevelAppendsExposedAndLogContext`, `Guard4jRulesTest`.
