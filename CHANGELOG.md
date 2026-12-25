# Changelog

## 1.0.1 (2026-12-25)

First release on Maven Central: `dev.guard4j:guard4j-api`, `dev.guard4j:guard4j-spring-boot-starter` and `dev.guard4j:guard4j-archunit`.

Compared with 1.0.0, no change to the supported Java API, the structure of the response, meter names or properties. The logger of the error line has a new name, see "Changed".

### Fixed

- A failed validation gets the same status, body and `fields` whether a controller throws it or it reaches `/error`. There, `@Valid` bodies and `@Validated` parameters had no `fields`, and constrained controller parameters answered `BAD_REQUEST` (400) instead of `VALIDATION_FAILED` (422) (ADR-007).
- An `ErrorResolver` of the application now also decides for invalid input in controllers, a `MethodArgumentNotValidException` or a `HandlerMethodValidationException`; the handlers had fixed `VALIDATION_FAILED`. It already decided for invalid return values. A resolver that answers every exception it does not know with a 500 has to return `CoreError.VALIDATION_FAILED` for a `MethodArgumentNotValidException`, and for a `HandlerMethodValidationException` only if `isForReturnValue()` is false: an invalid return value is the application's fault and stays `CoreError.INTERNAL_ERROR` (500), as with the default resolver.
- With `guard4j.include-debug-info` or `include-stack-trace`, `data.debug` no longer appears on `/error` for failed input validation: Spring's messages contain the rejected values. A violation that concerns no input has it on every path now.
- The log line of a `ConstraintViolationException` has the full paths of the violations also on `/error`.
- Two event classes that share a meter name with the same tags but different types (timer, distribution summary, counter): the class recorded second gets no meters of its own, with one warning that names both. Before, the conflict surfaced as a warning with every event or as a meter of two types (ADR-016).
- `Guard4jRules.noCauseIn` also forbids calls of `Throwable.initCause` in the packages. A test that passed can fail now: such a call gives an exception the cause that the rule excludes (ADR-020).

### Changed

- The error line is logged under the fixed name `dev.guard4j.errors`, before under the class name `dev.guard4j.spring.internal.error.LevelCategoryErrorLogger`. Change `logging.level` entries that name the old logger or one of its packages below `dev.guard4j`, and filters on the logger name in log pipelines: they no longer match, without an error. An entry for `dev.guard4j` still applies.
- Error names, this logger name, meter names and tags, MDC keys and properties are contract from now on: they are added to, but changed or removed only in a major version (ADR-022).
- The supported Java API is written down as a list of packages, including `dev.guard4j.spring.error` with `SpringError`; everything else, such as `dev.guard4j.spring.autoconfigure` and `dev.guard4j.spring.internal`, can change in any version (ADR-022). The bean methods of `Guard4jWebAutoConfiguration` are package-private.
- An event with a tag named `le` or `quantile` is reported like one named `level`: one warning of `EventMeters` that names class and component, without a stack trace.
- The request context asks for each header name once, regardless of case, and looks up the request once.
- The documentation shows `Guard4jRules` in a plain JUnit test, says that `@AnalyzeClasses` needs `archunit-junit5`, and explains how event type and component become a meter name.

## 1.0.0 (2026-12-25)

Released as a tag and on GitHub only; the artifacts are on Maven Central from 1.0.1 on.

Requires Java 21 and Spring Boot 4.1 or later; open source support for 4.0 ends on 2026-12-31.

### Coming from a build of this repository before 1.0.0

**Migration checklist**

Throwing errors:

- [ ] Replace every `Guard4jException.with(key, value)` with `expose(key, value)` if the client needs the value, or with `log(key, value)` if only operations do (ADR-020). `expose` takes only `String`, `Number`, `Boolean`, `Enum`, `Record` and collections of these; convert other values (`UUID`, `Instant`, …) to a string, and a collection with another element throws `IllegalArgumentException` at the call. Exception messages, request paths, configuration and statuses of upstream systems go to `log`, or nowhere. Validation fields go to `field(code, path)`, not into `data`.
- [ ] Replace `Guard4jException.data()` with `exposed()`; the log context is `logContext()`, the fields are `fields()`. All three are unmodifiable and keep the order of the calls. These methods, `expose`, `log`, `field`, `error()` and `toString()` are final; a subclass that overrides one no longer compiles.
- [ ] Replace the removed `CoreError` values: `DATABASE_ERROR` with `DATABASE_UNAVAILABLE` for a transient failure, otherwise `INTERNAL_ERROR`; `INSUFFICIENT_PERMISSIONS` with `ACCESS_DENIED`; `REQUIRED_FIELD_MISSING`, `INVALID_FORMAT` and `INVALID_VALUE` with `VALIDATION_FAILED` and `field(code, path)`, which answers 422 instead of 400. `INSUFFICIENT_FUNDS` belongs into an enum of the application.
- [ ] Replace `HttpStatus.of(value, reason)` with `new HttpStatus(value)`; `reason()` is gone. The constants are the statuses the library uses: `PAYMENT_REQUIRED`, `PRECONDITION_FAILED`, `LOCKED`, `HTTP_VERSION_NOT_SUPPORTED`, `INSUFFICIENT_STORAGE` and the 2xx constants are gone, and so are the `is…()` methods.
- [ ] Optional: add `dev.guard4j:guard4j-archunit` in test scope, paste [the rules](docs/guide/claude-md-block.md) into the application's `CLAUDE.md` and check them with `Guard4jRules.all()`. An exception with a field of a `Guard4jError` type has to extend `Guard4jException`.

Clients:

- [ ] `error.severity` and `error.httpStatus` are gone from the response; read the status from `status` (ADR-008).
- [ ] `TOKEN_EXPIRED` means only that a JWT has expired. Any other rejected token, also an opaque token, a one-time token or a nonce, is `INVALID_CREDENTIALS`: refresh on the first, log in again on the second (ADR-011).
- [ ] Unknown persistence failures return non-retryable `INTERNAL_ERROR`; pessimistic lock failures are retryable, optimistic lock failures require reloading. A `ConstraintViolationException` that concerns no parameter, such as an invalid method result, returns 500, not 422, also on `/error`.
- [ ] `data` is always an object and `fields` always an array: `{}` and `[]` instead of `null` or a missing key, on every path including `/error`. Replace null checks with emptiness checks.
- [ ] A field's `path` keeps indexes and keys of lists, maps and sets: `urls[0]`, `candidates[2].url`, `aiParts[key]`, `tags[]`, `[1].url` for a list sent as the body. A `@Validated` method parameter is no longer reduced to the last name: `candidates[2].url` instead of `url`, and inside an object the path starts at the object (ADR-008). Clients that map `path` to form fields by the last name need the full path.
- [ ] A subclass of `IOException`, `PersistenceException`, `NonTransientDataAccessException` or `CannotCreateTransactionException` that carries a status, such as with `@ResponseStatus`, answers with it instead of 500.
- [ ] A `ResponseStatusException`, `@ResponseStatus` or `sendError` with 409 is `RESOURCE_CONFLICT`, with 410 `RESOURCE_GONE`, no longer `HTTP_409` and `HTTP_410`; `sendError(404)` is `RESOURCE_NOT_FOUND`, no longer `ENDPOINT_NOT_FOUND` (table in ADR-005).

Events:

- [ ] Replace `Guard4j.getEmitter(Foo.class)` and `EmitterFactory.getEmitter(String)` with `Emitter.of(Foo.class)`. The classes `Guard4j`, `EmitterFactory` and `DefaultEmitter` are gone; `Emitter` is a final class, so recompile callers and replace implementations with an `ObservabilityProcessor`.
- [ ] Remove overrides of `ObservableEvent.eventType()` and `timestamp()`. Use a separate record per event type; the type is the simple class name in kebab-case.

Beans and types of the starter:

- [ ] Replaceable beans of the error handling are `ErrorResolver`, `ErrorLogger` and `ErrorMetrics`. `ErrorSerializer` is gone: render `ErrorResponse` with a message converter. `SeverityOverrides` is no longer a bean; `guard4j.level-overrides` stays.
- [ ] The default `ErrorMetrics` bean exists only with a `MeterRegistry`, like `EventMetrics`, and only in a web application without `guard4j.web.enabled=false`; there is no no-op bean. Inject it as `ObjectProvider<ErrorMetrics>`.
- [ ] `ErrorResolver.resolve()` returns `WebError`. Replace `SpringError.fromException(ex)`, `fromExceptionWithFallback(ex)` and `forStatus(status)` with `resolve(ex)` of the injected `ErrorResolver`. `ErrorLogger.log()` gets `null` as cause on the `/error` dispatch of a request without an exception.
- [ ] `ObservabilityProcessor` has one method, `process(event, severity, loggerName)`, formerly `processWithSeverity`; `processAsync()` and `setContextExtractor()` are gone. Adapters replace `EmitterFactory.setProcessor` with `Emitter.register(processor)` and close the returned token on shutdown. `ContextExtractor` has only `extractContext()`.
- [ ] An application that validates an object itself and throws `VALIDATION_FAILED` turns the violations into fields with `FieldErrors.of(violations)` (`dev.guard4j.spring.api`), so the paths match those of Guard4j.
- [ ] Change imports: `ErrorResponse` (from `dev.guard4j.spring.error`), `UserIdSource` and `EventMetrics` (from `dev.guard4j.spring.observability`) are in `dev.guard4j.spring.api`; `ErrorResponse.FieldError` is `dev.guard4j.error.FieldError(code, path)`, without `value`.
- [ ] Do not use `dev.guard4j.spring.internal`: the handlers, the `/error` controller and the defaults of the beans are there now and can change in any release.
- [ ] `ErrorEventPublisher`, `Guard4jErrorEventPublisher`, `ErrorOccurredEvent` and `ContextConfig` are gone; the last one is now the properties `guard4j.observability.context.*`.

Configuration, logs and metrics:

- [ ] Remove `guard4j.observability.logging-enabled`, `include-mdc`, `metrics-prefix` and `context.include-trace-id`, `include-user-id`, `include-correlation-id`: Spring Boot ignores them silently. Switch event lines off through the log level of the emitting class.
- [ ] Replace `guard4j.observability.metrics-enabled=false` with `management.metrics.enable.guard4j=false`; the old property is gone and ignored silently, so the meters would come back. An `EventMetrics` bean of the application is always called now.
- [ ] All meters start with `guard4j`, not with the application name (ADR-021). Set `management.metrics.tags.application` and change dashboards, alerts and `management.metrics.distribution.*` properties: `<application>_events_total` is `guard4j_events_total{application="…"}`.
- [ ] The MDC keys `guard4j.app`, `guard4j.event.level`, `guard4j.event.timestamp` and `guard4j.event.metric` are gone; the log line itself has time and level.
- [ ] The logger of the error line is `dev.guard4j.spring.internal.error.LevelCategoryErrorLogger`; change `logging.level.*` entries that name the old one in `dev.guard4j.spring.error`. The line ends with what the exception exposes and its log context, as `key=value`; adjust log parsers that expect it to end with the exception type.
- [ ] `level-overrides`, dashboards and alerts that name an error from the tables below need the new name.
- [ ] Two event classes with the same simple name and different `@MetricTag` components: the class recorded second gets no meters of its own. An event with a tag named `le` or `quantile` gets none either. Two meters of different events that a registry exports under the same name are no longer detected.

**`SpringError` values that are `CoreError` values now** (same name and status)

| Name | Severity before | Severity now | Message before → now |
|------|-----------------|--------------|----------------------|
| `ACCESS_DENIED` | INFO | **WARN** | unchanged |
| `BUSINESS_RULE_VIOLATION` | WARN | WARN | Business rule validation failed → Business rule violation |
| `EXTERNAL_SERVICE_TIMEOUT` | WARN | WARN | External service request timeout → External service timeout |
| `EXTERNAL_SERVICE_UNAVAILABLE` | WARN | WARN | External service is unavailable → External service unavailable |
| `QUOTA_EXCEEDED` | WARN | WARN | Quota limit exceeded → Quota exceeded |
| `RATE_LIMIT_EXCEEDED` | WARN | WARN | unchanged |

**`SpringError` values removed without replacement:** `BUSINESS_INVALID_STATE`, `BUSINESS_OPERATION_NOT_ALLOWED`, `DATA_INCONSISTENT_STATE`, `SECURITY_VIOLATION`, `SYSTEM_CONFIGURATION_ERROR`, `VALIDATION_INVALID_ARGUMENT`, `VALIDATION_INVALID_FORMAT`, `VALIDATION_MISSING_REQUIRED_FIELD`. The library never produced them; throw a `CoreError` or an error of your own.

**Renamed or merged values**

| Before (`SpringError`) | Now | What changes for a client or an alert |
|------------------------|-----|----------------------------------------|
| `DATA_NOT_FOUND`, missing route (Spring's exception) | `ENDPOINT_NOT_FOUND` | message "Endpoint not found", category `VALIDATION` |
| `DATA_NOT_FOUND`, missing data | `CoreError.RESOURCE_NOT_FOUND` | |
| `DATA_DUPLICATE_RESOURCE` | `CoreError.RESOURCE_ALREADY_EXISTS` | |
| `DATA_INTEGRITY_VIOLATION`, `DATA_OPTIMISTIC_LOCK_FAILURE` | `CoreError.RESOURCE_CONFLICT` | |
| `DATA_PESSIMISTIC_LOCK_FAILURE`, `DATA_LOCK_ACQUISITION_FAILED` | `CoreError.DATABASE_UNAVAILABLE` | 503, retryable |
| `VALIDATION_INVALID_INPUT`, `VALIDATION_CONSTRAINT_VIOLATION` | `CoreError.VALIDATION_FAILED` | this value answers 422 now, not 400 |
| `BAD_CREDENTIALS`, `ACCOUNT_LOCKED` | `CoreError.INVALID_CREDENTIALS` | |
| `ACCOUNT_DISABLED` | `CoreError.INVALID_CREDENTIALS` | status 403 → 401 |
| `ACCOUNT_EXPIRED` | `CoreError.INVALID_CREDENTIALS` | `INFO` → `WARN` |
| `INSUFFICIENT_AUTH` | `CoreError.AUTHENTICATION_REQUIRED` | `INFO` → `WARN` |
| `OAUTH_ERROR`, `SESSION_ERROR` | `CoreError.AUTHENTICATION_REQUIRED` | |
| `INVALID_TOKEN` | `CoreError.INVALID_CREDENTIALS`, for an expired JWT `CoreError.TOKEN_EXPIRED` | |
| `DATABASE_UNAVAILABLE` | `CoreError.DATABASE_UNAVAILABLE` | |
| `EXTERNAL_API_ERROR` | `CoreError.EXTERNAL_SERVICE_ERROR` | |
| `SYSTEM_DATABASE_ERROR`, `SYSTEM_TRANSACTION_FAILED` | `CoreError.INTERNAL_ERROR` | not retryable by default |
| `SYSTEM_DATABASE_CONNECTION_FAILED` | `CoreError.INTERNAL_ERROR` | non-transient Spring resource failure |
| `SYSTEM_DATABASE_TEMPORARY_FAILURE` | `CoreError.DATABASE_UNAVAILABLE` | `WARN` → `ERROR` |
| `OAUTH_CONFIG_ERROR` | `CoreError.CONFIGURATION_ERROR` | |
| `INTERNAL_SERVER_ERROR`, `INTERNAL_AUTH_ERROR`, `UNKNOWN_ERROR` | `CoreError.INTERNAL_ERROR` | |
| `SYSTEM_IO_ERROR` | `CoreError.INTERNAL_ERROR` | not retryable any more |
| `VALIDATION_METHOD_NOT_ALLOWED` | `METHOD_NOT_ALLOWED` | |
| `VALIDATION_INVALID_JSON` | `MESSAGE_NOT_READABLE` | message "Request body cannot be read" |
| `VALIDATION_MISSING_PARAMETER` | `MISSING_PARAMETER` | |
| `VALIDATION_TYPE_MISMATCH` | `TYPE_MISMATCH` | |
| `VALIDATION_BINDING_ERROR` | `BINDING_ERROR` | |

**Also removed:** `Severity.isError()`, `isProductionLevel()`, `isMoreSevereThan()`, `isAtLeast()` (use `compareTo`) and `Guard4jProperties.getObservabilityOrDefault()`, `getWebOrDefault()` and `Context.defaults()` (use `observability()`, `web()` and `observability().context()`, which are never `null`).

**Behaviour, logs and metrics**

- A handled error is one log line and one count; `error-occurred-event` no longer appears in logs or in `guard4j.events`.
- `guard4j.http.errors` has no `level` tag; the event meters write `level` in lower case.
- The request context is in the MDC of every log line as `traceId`, `userId`, `correlationId`, not as `guard4j.context.*` of event lines.
- `userId` is no longer taken from a request header.
- In a web request, event log lines take the context from the MDC. After Spring Security only `userId` is added, so custom context fields have to be available before it.
- Access denied for an anonymous user goes to Spring Security's entry point (401) instead of 403.
- A `Guard4jException` keeps its own error also when its cause is an `AccessDeniedException` or a `ConstraintViolationException`.

### Coming from the code published on GitHub in 2025

- Java package and Maven groupId moved from `de.ferderer.guard4j` to `dev.guard4j`.
- `AppException`/`ErrorCodes` are now `Guard4jException`/`CoreError`, `Level` is `Severity`.
- Spring Security errors are grouped (`AUTH_ACCESS_DENIED` → `ACCESS_DENIED`, `AUTH_INVALID_CREDENTIALS` → `INVALID_CREDENTIALS`, …, ADR-011).
- `error` in the response is an object: `$.error.name` instead of `$.error` (ADR-008).
- The application no longer has to exclude `ErrorMvcAutoConfiguration`; keeping the exclude is recommended (ADR-007).
- The handled-error counter is `guard4j.http.errors`, its `category` tag is `NONE` without a category, and `level` tags are lower case in the event meters; the error counter has none. The empty timer for errors is gone: count warnings and errors with `guard4j_events_total{level=~"warn|error"}`.
- `@Validated` parameter violations answer `VALIDATION_FAILED` (422). The `code` of a field is the constraint name, such as `NotBlank`.
- `IllegalArgumentException`, `IllegalStateException`, `UnsupportedOperationException` and `SecurityException` answer 500 instead of 400/409/501/403.
- New `Category.INTERNAL` (not retryable, ADR-002) for unexpected exceptions, configuration errors and `NOT_IMPLEMENTED`.
- A validation field is `code` and `path`; `value` is gone.
- A handled error is one log line and one count; it is no longer an event (ADR-014).
- `ObservabilityProcessor` and `ContextExtractor` have one method each; `ContextConfig` is replaced by the properties `guard4j.observability.context.*`.
