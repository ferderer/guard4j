# Observability of the Spring Boot starter

Two paths, one for each kind of thing that happens:

- **A business event** you emit becomes a structured log line and, with a `MeterRegistry`, an event metric.
- **A handled error** becomes one log line and one count of `<prefix>.http.errors`. It is not an event.

In a web application, the context of the request is in the MDC, so every log line of the request carries it.

## Dependencies

Event logging needs only SLF4J. Metrics need a `MeterRegistry`, usually from Actuator (`spring-boot-starter-actuator`); for Prometheus add `micrometer-registry-prometheus`.

## Configuration

| Property | Default | Effect |
|----------|---------|--------|
| `guard4j.observability.enabled` | `true` | `false`: emitted events are dropped, no request context in the MDC |
| `guard4j.observability.logging-enabled` | `true` | log events |
| `guard4j.observability.include-mdc` | `true` | put event fields into the MDC |
| `guard4j.observability.metrics-enabled` | `true` | record metrics |
| `guard4j.observability.metrics-prefix` | `spring.application.name`, else `guard4j` | prefix of all meter names |
| `guard4j.observability.context.enabled` | `true` | put the context into the MDC |
| `guard4j.observability.context.include-trace-id` | `true` | `traceId` |
| `guard4j.observability.context.include-user-id` | `true` | `userId` |
| `guard4j.observability.context.include-correlation-id` | `true` | `correlationId` |
| `guard4j.observability.context.custom-fields[n].name` / `.source` / `.key` | – | a further value from the `mdc`, a request `header` or a request `attribute` |

```yaml
guard4j:
  observability:
    context:
      custom-fields:
        - name: tenantId
          source: header
          key: X-Tenant
```

## Metrics

The names below use the prefix `guard4j`; with `spring.application.name=user-service` they are `user-service.events` and so on.

- **`guard4j.events`**: counter of events, incremented by `metric()`; tags `event_type`, `level`. An event with `metric() <= 0` produces no meter.
- **`guard4j.http.errors`**: counter of errors handled by the exception handlers and the `/error` controller; tags `error` (the error name), `status`, `category` (`NONE` without category). Paths, user IDs and other free values are never tags.

`level` values are lower case.

### Meters of an event's own

Record components marked `@MetricTag` or `@Measured` give the event meters of its own, named after its event type (ADR-016). Unmarked components are logged only.

```java
enum Section { BLOG, PROJECTS }

record PageServed(@MetricTag Section section, @MetricTag boolean bot,
                  @Measured Duration duration, String path) implements ObservableEvent {}
```

- **`@MetricTag`**: an enum or a `boolean`/`Boolean`. Tag key in snake_case, value in lower case, `null` as `none`. `level` is reserved.
- **`@Measured`**: a `Duration` becomes a timer, a number a distribution summary, named `<prefix>.event.<event type>.<component>` (`guard4j.event.page.served.duration`). Values must be non-negative and finite, durations at most about 292 years (Micrometer's long nanoseconds); others are not recorded, with a warning.
- Tags of every own meter: the `@MetricTag` components plus `level`.
- An event with tags but no measurement gets a counter `<prefix>.event.<event type>` (incremented by `metric()`).
- The processor derives the type only from the event class (`PageServed` → `page-served`). Use a separate record per type. Each class owns one set of meter names.
- Names and labels are checked as the registry exports them (its naming convention). If two meters of one event, or an event and an earlier one, would export under the same name, or a tag would become a reserved (`le`, `quantile`, `level`) or repeated label, the event gets no meters of its own, with a warning.
- The event still counts in `guard4j.events`; `metric() <= 0` produces no meter at all.

Buckets and percentiles come from Boot, by meter name:

```yaml
management.metrics.distribution.slo.guard4j.event.page.served.duration: 10ms, 50ms, 250ms
```

The check covers Guard4j's own meters and tags, against the registries attached when an event is first recorded. Common tags, `MeterFilter`s and registries added later are the application's configuration and are not checked: a common tag can still clash with an event tag after conversion. A test that scrapes `/actuator/prometheus` with the real configuration catches that.

Counts per entity (views per article, revenue per customer) are analytics, not metrics: keep them in the application's own store.

### Prometheus queries

```promql
sum by (event_type) (guard4j_events_total)
sum by (error) (rate(guard4j_http_errors_total[5m]))
sum(rate(guard4j_events_total{level=~"warn|error|fatal"}[5m]))
```

## Logging

An event is logged to the logger of the emitting class, at the emitter's level, with the fields of the event record:

```
2026-11-25 18:42:31.502 [main] INFO  c.e.PaymentService -- Guard4j event: payment-processed-event {paymentId=P-1, amount=12.50}
```

Events that are not records are logged with their type only. A `Duration` field is logged in milliseconds with its unit, at most three decimals: `duration=71.993ms`, not `PT0.0719925S` (ADR-017). The MDC carries the same value. If the logger's level is disabled, nothing is collected.

A handled error is one line of `dev.guard4j.spring.error.LevelCategoryErrorLogger`, at the error's severity:

```
404 ENDPOINT_NOT_FOUND — GET /orders/7 (NoResourceFoundException)
```

Status, error name, method, path and the type of the exception. The message of the exception is added only for `SYSTEM`, `INTERNAL` and `EXTERNAL` errors at `WARN`, with the stack trace from `ERROR` on (then also for errors without a category); messages of other errors can repeat what the client sent. The `with()` data of an exception is not logged. The context comes from the MDC.

Event fields are written to logs as they are: do not put secrets or personal data you must not log into an event.

### MDC

Guard4j sets these keys. A key that already has a value is left as it is, and only what Guard4j added is removed again.

**For a whole request** (`guard4j.observability.context.enabled`):

| Key | Value |
|-----|-------|
| `traceId` | only if the MDC has none: with Micrometer Tracing, `traceId` and `spanId` come from tracing. Otherwise the headers `traceId`, `trace_id`, `X-Trace-Id`, `traceid`, then the W3C `traceparent` header |
| `userId` | the `UserIdSource` bean (Spring Security's principal name by default), then MDC keys `userId`, `user_id`, `username`. Never a request header: the client could claim to be anyone |
| `correlationId` | MDC, then headers such as `X-Correlation-ID` and `X-Request-ID` (set by the client) |
| your `custom-fields` | the configured source |

Two filters do this: one early, so that security filters already log with the context, and one after them, which adds only `userId`, when the user is known. An error raised inside the security filter chain gets the user too. Outside a request, the context is added to event log lines only.

Behind the second filter, event lines take the context from the MDC and do not read it again. Apart from `userId`, a value that only a security filter or later code makes known, such as a tenant taken from a token, is therefore missing there, as is a user who logs in within the controller. Put such a value into the MDC where it becomes known.

Behind a gateway that sets a trusted user header, add it yourself:

```yaml
guard4j.observability.context.custom-fields:
  - name: userId
    source: header
    key: X-User-ID
```

**For the log call of an event** (`include-mdc`):

- `guard4j.event.type`, `guard4j.event.level` (`INFO`, `WARN`, …), `guard4j.event.timestamp`, `guard4j.event.metric`
- `guard4j.event.data.<field>`: each field of a record event, for JSON log encoders
- `guard4j.app`: the application name

JSON encoders such as Spring Boot's `logging.structured.format.console=ecs` write all MDC keys. A text pattern names them:

```properties
logging.pattern.level=%5p [%X{correlationId:-} %X{userId:-}]
```

## Replacing parts

Register a bean to replace a default: `UserIdSource`, `ContextExtractor`, `EventMetrics`, or the whole `ObservabilityProcessor`.

```java
@Bean
ObservabilityProcessor observabilityProcessor() {
    return (event, severity, loggerName) -> audit.write(event, severity);
}
```
