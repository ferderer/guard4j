---
status: accepted
date: 2025-09-07
origin: user
---

# ADR-012 — One emitter per class

## Context and Problem Statement

Business events should be emitted as easily as log lines are written, and be configurable per class and package like any other logger.

## Considered Options

* An emitter per class (chosen)
* A static `Guard4j.log(event)` that finds the calling class in the stack trace
* `log.info(event)` with an SLF4J or Logback interceptor
* Logger names by event type

## Decision Outcome

A class gets its emitter as it gets its logger:

```java
private static final Emitter events = Emitter.of(OrderService.class);

events.info(new OrderPlaced(orderId, amount));
```

The methods `trace`, `debug`, `info`, `warn` and `error` take an `ObservableEvent` and set the severity. The logger name of the line is the emitting class, so log levels per package apply to events too.

One processor is active per Guard4j class loader. The last registration wins, even for existing
emitters. Closing a registration clears it only if it still owns the slot. Earlier registrations
never resume; without an owner, emission is a no-op. Disabled contexts do not register.

### Options not chosen

* **Stack-trace inspection** — costs time on every event; loggers switch caller information off by default for that reason.
* **An interceptor** — binds to one logging backend, and SLF4J has no `info(Object)`.
* **Logger names by event type** — levels could not be set per package.

## Validation

* Classification: **implemented**
* Date: 2026-12-24
* `ObservabilityWiringTest` checks both context close orders and emission after shutdown.
* Evidence: `Emitter.of(Class)` is the only way to get the final `Emitter`; `Emitter.register` returns the adapter's ownership token. `SpringObservabilityProcessor` logs to the logger of the emitting class; tests `ObservabilityWiringTest.anApplicationsOwnProcessorReceivesTheEvents`, `SpringObservabilityProcessorTest.shouldLogTheFieldsOfARecordEvent`.
