# Changelog

## 1.0.0 (unreleased)

First release for Maven Central: `dev.guard4j:guard4j-api` and `dev.guard4j:guard4j-spring-boot-starter`.

Requires Java 21 and Spring Boot 4.1 or later; open source support for 4.0 ends on 2026-12-31.

### Coming from a build of this repository before 1.0.0

**Migration checklist for application adapters**

- Replace `SpringError.fromException(ex)` with `resolver.resolve(ex)` using the injected `ErrorResolver` (default `SpringErrorResolver`). Implementations now return `WebError`, not `Guard4jError`.
- Remove `ObservableEvent.eventType()` overrides. Use a separate record per event type. Update dashboards and alerts to the kebab-case simple class name.
- `Emitter` is a final class, not an interface. Recompile callers, replace custom implementations with an `ObservabilityProcessor`, and replace `EmitterFactory.getEmitter(String)` with `Guard4j.getEmitter(Foo.class)` or `Emitter.of(Foo.class)`. `DefaultEmitter` and `EmitterFactory` are gone. Adapters replace `EmitterFactory.setProcessor` with `Emitter.register(processor)` and close the returned token on shutdown.
- Move `CoreError.INSUFFICIENT_FUNDS` to the relevant domain enum. Replace `SpringError.DATABASE_UNAVAILABLE` with `CoreError.DATABASE_UNAVAILABLE` (same code and status).
- Unknown persistence failures now return non-retryable `INTERNAL_ERROR`; pessimistic lock failures are retryable, optimistic lock failures require reloading. Invalid method results return 500, not 422. Parameter errors expose only the last property or parameter name.

**Removed types**

- `ContextConfig`, with `CustomField` and `FieldSource`: now the properties `guard4j.observability.context.*` (`Guard4jProperties.Context`, `CustomField`, `FieldSource`).
- `ErrorEventPublisher`, `Guard4jErrorEventPublisher` and `ErrorOccurredEvent`.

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
| `DATA_NOT_FOUND`, missing route | `ENDPOINT_NOT_FOUND` | message "Endpoint not found", category `VALIDATION` |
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
| `INVALID_TOKEN` | `CoreError.TOKEN_EXPIRED` | |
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

`level-overrides` and dashboards that name an old value need the new one.

**Removed methods and constants**

- `Severity.isError()`, `isProductionLevel()`, `isMoreSevereThan()`, `isAtLeast()`: compare with `compareTo`.
- `HttpStatus.is1xxInformational()`, `is2xxSuccessful()`, `is3xxRedirection()`, `is4xxClientError()`, `is5xxServerError()`, `isError()`: use `value()`.
- `HttpStatus.OK`, `CREATED`, `ACCEPTED`, `NO_CONTENT`: an error has no 2xx status.
- `ContextExtractor.extractTraceId()`, `extractUserId()`, `extractCorrelationId()`, also on `SpringContextExtractor`.
- `ObservabilityProcessor.process()`, `processAsync()`, `setContextExtractor()`.
- `SpringError.fromExceptionWithFallback()`.
- `ErrorResponse.FieldError.value()`.
- `Guard4jProperties.getObservabilityOrDefault()`: use `observability()`, which is never `null`.

**Changed signatures**

- `ErrorResolver.resolve()` returns `WebError`.
- `ErrorResponse.FieldError(code, path)`.
- The constructors of the exception handlers and of `Guard4jErrorController` take no `ErrorEventPublisher`; `MicrometerErrorMetrics` takes no `SeverityOverrides`.
- `Guard4jProperties.Observability` starts with `enabled`; `SpringContextExtractor` takes `Guard4jProperties.Context`.
- `ErrorLogger.log()` gets `null` as cause on the `/error` dispatch of a request without an exception.

**Behaviour, logs and metrics**

- A handled error is one log line and one count; `error-occurred-event` no longer appears in logs or in `<prefix>.events`.
- `<prefix>.http.errors` has no `level` tag; the event meters write `level` in lower case.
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
- The handled-error counter is `<prefix>.http.errors`, its `category` tag is `NONE` without a category, and `level` tags are lower case in the event meters; the error counter has none. The empty timer `<prefix>.errors` is gone: count warnings and errors with `<prefix>.events{level=~"warn|error|fatal"}`.
- `@Validated` parameter violations answer `VALIDATION_FAILED` (422); `ErrorSerializer.serializeValidation` takes the error as first argument. The `code` of a field is the constraint name, such as `NotBlank`.
- `IllegalArgumentException`, `IllegalStateException`, `UnsupportedOperationException` and `SecurityException` answer 500 instead of 400/409/501/403.
- New `Category.INTERNAL` (not retryable, ADR-002) for unexpected exceptions, configuration errors and `NOT_IMPLEMENTED`.
- A validation field is `code` and `path`; `value` is gone.
- A handled error is one log line and one count; it is no longer an event (ADR-014).
- `ObservabilityProcessor` and `ContextExtractor` have one method each; `ContextConfig` is replaced by the properties `guard4j.observability.context.*`.
