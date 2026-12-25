# Architecture Decision Records — Index

The decisions behind Guard4j that matter to its users. Each ADR states the decision as it stands today; a decision that no longer holds is rewritten or removed, not kept as superseded. The format is [MADR](https://adr.github.io/madr/).

**Status** is the state of the decision. **Implementation** is the state of the code, checked against the repository in the Validation section of each ADR.

## Level 1 — Error model

| ADR | Title | Status | Implementation |
|---|---|---|---|
| [ADR-001](adr/ADR-001-Classification-Dimensions.md) | One interface per classification dimension | Accepted | Implemented |
| [ADR-002](adr/ADR-002-Category-Internal.md) | Category INTERNAL for failures a retry cannot fix | Accepted | Implemented |
| [ADR-003](adr/ADR-003-Plain-String-Messages.md) | Error messages are plain strings, not translated | Accepted | Implemented |
| [ADR-004](adr/ADR-004-Domain-and-Technical-Errors.md) | Domain errors per bounded context, technical errors platform-wide | Accepted | Implemented |
| [ADR-005](adr/ADR-005-Error-Catalogues.md) | CoreError and SpringError are split by meaning | Accepted | Implemented |
| [ADR-020](adr/ADR-020-Client-Data-and-Log-Context.md) | Client data and log context are separate channels | Accepted | Implemented |

## Level 2 — Error handling in Spring Boot

| ADR | Title | Status | Implementation |
|---|---|---|---|
| [ADR-006](adr/ADR-006-Enabled-by-Default.md) | Active by default, controlled by `guard4j.enabled` | Accepted | Implemented |
| [ADR-007](adr/ADR-007-One-Error-Path.md) | One error path: exception handler and `/error` controller | Accepted | Implemented |
| [ADR-008](adr/ADR-008-Error-Response.md) | Error response: the error as an object with what a client acts on | Accepted | Implemented |
| [ADR-009](adr/ADR-009-Replaceable-Beans.md) | Resolver, logger and metrics are replaceable beans | Accepted | Implemented |
| [ADR-010](adr/ADR-010-Spring-Security-Optional.md) | Spring Security is optional | Accepted | Implemented |
| [ADR-011](adr/ADR-011-Spring-Security-Exceptions.md) | Spring Security exceptions map to grouped errors | Accepted | Implemented |

## Level 3 — Business events

| ADR | Title | Status | Implementation |
|---|---|---|---|
| [ADR-012](adr/ADR-012-Emitter.md) | One emitter per class | Accepted | Implemented |
| [ADR-013](adr/ADR-013-Events-as-Records.md) | Events are plain records | Accepted | Implemented |

## Level 4 — Logs and metrics

| ADR | Title | Status | Implementation |
|---|---|---|---|
| [ADR-014](adr/ADR-014-One-Log-Line-One-Counter.md) | One log line and one counter per error | Accepted | Implemented |
| [ADR-015](adr/ADR-015-Request-Context.md) | The framework adapter supplies the request context | Accepted | Implemented |
| [ADR-016](adr/ADR-016-Event-Metrics.md) | Event metrics are opt-in per record component | Accepted | Implemented |
| [ADR-017](adr/ADR-017-Durations-in-Milliseconds.md) | Durations are logged in milliseconds | Accepted | Implemented |
| [ADR-018](adr/ADR-018-No-Backend-Export.md) | No direct export to metric and log backends | Accepted | Implemented |
| [ADR-021](adr/ADR-021-Application-Tag.md) | The application is a tag, not part of the meter name | Accepted | Implemented |

## Level 5 — Project

| ADR | Title | Status | Implementation |
|---|---|---|---|
| [ADR-019](adr/ADR-019-Apache-License.md) | Apache License 2.0 | Accepted | Implemented |
| [ADR-022](adr/ADR-022-Supported-Java-API.md) | The supported Java API and the operational contract | Accepted | Implemented |
