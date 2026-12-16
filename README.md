# Guard4j
*– Guard4j events describe what happens in your domain, not how you measure it.*

Production-grade error handling and observability for Java applications. A small framework-agnostic core (`guard4j-api`) plus a Spring Boot starter; Quarkus and Micronaut adapters are planned.

## The Problem

Enterprise Java applications typically suffer from inconsistent error handling that breaks down in production:

- Generic `Map<String, Object>` error responses that clients can't reliably parse
- Framework-specific error handling that doesn't work when you switch frameworks
- No built-in observability - errors disappear into logs without metrics or alerting
- Testing nightmares where MockMvc tests pass but production servlet errors fail

## The Solution

Errors are type-safe enums that implement only the classification dimensions they need (`WebError` for the HTTP status, `Categorizable` for retry logic, `Severable` for log level and alerting). Context goes into the exception fluently:

```java
throw new Guard4jException(CoreError.BUSINESS_RULE_VIOLATION)
    .with("rule", "DAILY_TRANSFER_LIMIT")
    .with("limit", 10000)
    .with("attempted", 15000);
```

Business events are plain records, emitted through a class-specific emitter. One call produces a Micrometer metric and a structured log entry:

```java
public class PaymentService {
    private static final Emitter events = Guard4j.getEmitter(PaymentService.class);

    public void processPayment(Payment payment) {
        events.info(new PaymentProcessedEvent(payment.id(), payment.amount()));
    }
}

public record PaymentProcessedEvent(String paymentId, BigDecimal amount) implements ObservableEvent {}
```

The Spring Boot starter turns every exception into the same response body, whether it is thrown in a controller or reaches the servlet `/error` page:

```json
{
  "timestamp": 1794154387276,
  "status": 404,
  "error": {
    "name": "RESOURCE_NOT_FOUND",
    "code": "resource-not-found",
    "message": "Resource not found",
    "category": "BUSINESS",
    "httpStatus": 404,
    "retryable": false,
    "severity": "INFO"
  },
  "data": { "resource": "test-item", "id": "123" },
  "fields": null
}
```

`error` is the error enum with all its dimensions, including dimensions your application adds through its own interfaces. `fields` lists the invalid fields for validation errors (HTTP 422). The request path is only logged and is not sent to the client.

**Everything added with `with()` is sent to the client** as `data`. Keep internal details out of it, or wrap them as the exception's cause.

One processor is active per Guard4j class loader. The last enabled context to register wins.
Closing an older context has no effect. Closing the current owner drops subsequent events until
another registration; it does not reactivate a previous context. Disabled contexts do not register.

## Quick Start (Spring Boot)

### 1. Add the dependency

```xml
<dependency>
    <groupId>dev.guard4j</groupId>
    <artifactId>guard4j-spring-boot-starter</artifactId>
    <version>1.0.0</version>
</dependency>
```

Not yet published to Maven Central; build it locally with `mvn install` (see [Build](#build)).

The starter brings only `guard4j-api` with it and uses what your application already has: for error handling add `spring-boot-starter-webmvc`. Events also work without a web stack.

We recommend excluding Boot's error handling, Guard4j replaces it:

```java
@SpringBootApplication(exclude = ErrorMvcAutoConfiguration.class)
```

It is not required, Boot's `BasicErrorController` backs off by itself. Do not exclude it if you switch Guard4j's error handling off (`guard4j.enabled`, `guard4j.web.enabled`). Reasons: [ADR-007](docs/adr/ADR-007-One-Error-Path.md).

### 2. Define your errors

```java
public enum PaymentError implements WebError, Categorizable, Severable {
    PAYMENT_GATEWAY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Payment gateway temporarily unavailable",
        Severity.ERROR, Category.EXTERNAL),
    DAILY_LIMIT_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY, "Daily payment limit exceeded",
        Severity.WARN, Category.BUSINESS);

    private final HttpStatus httpStatus;
    private final String message;
    private final Severity severity;
    private final Category category;

    PaymentError(HttpStatus httpStatus, String message, Severity severity, Category category) {
        this.httpStatus = httpStatus;
        this.message = message;
        this.severity = severity;
        this.category = category;
    }

    @Override public HttpStatus httpStatus() { return httpStatus; }
    @Override public String message() { return message; }
    @Override public Severity severity() { return severity; }
    @Override public Category category() { return category; }
}
```

`code()` is derived from the name (`DAILY_LIMIT_EXCEEDED` → `daily-limit-exceeded`), `isRetryable()` from the category. See the [error definition guide](docs/guide/error-definition.md).

### 3. What the starter provides

- `@RestControllerAdvice` and `/error` controller sharing one code path. The response is JSON, unless the application has a message converter for `ErrorResponse` that matches the `Accept` header, e.g. an HTML error page for browsers
- Validation errors with their `fields` (422): `@Valid` bodies, constraints on controller parameters, class-level constraints. Each field is `code` and `path`; the rejected value is never sent back
- Mapping of common Spring, validation and persistence exceptions and of all Spring Security exceptions (e.g. `INVALID_CREDENTIALS`, `ACCESS_DENIED`, `TOKEN_EXPIRED`, `CSRF_ERROR`). Access denied for an anonymous user is left to Spring Security's entry point
- Replaceable beans: `ErrorResolver`, `ErrorSerializer`, `ErrorLogger`, `ErrorMetrics`, `UserIdSource`, `ContextExtractor`, `EventMetrics`, `ObservabilityProcessor`
- One log line and one counter per handled error; the request context (`traceId`, `userId`, `correlationId`) in the MDC of every log line
- Structured logs and Micrometer metrics for your business events ([observability](guard4j-spring/OBSERVABILITY.md)); the meters need a `MeterRegistry`, e.g. from `spring-boot-starter-actuator`

### 4. Error codes

`error.name` in the response is part of your API. `CoreError` holds what has a meaning beyond the framework; your code throws these, and the starter maps to them where an exception means the same.

| Status | Error names |
|--------|-------------|
| 400 | `REQUIRED_FIELD_MISSING`, `INVALID_FORMAT`, `INVALID_VALUE` |
| 401 | `AUTHENTICATION_REQUIRED`, `INVALID_CREDENTIALS`, `TOKEN_EXPIRED` |
| 403 | `ACCESS_DENIED`, `INSUFFICIENT_PERMISSIONS` |
| 404 | `RESOURCE_NOT_FOUND` |
| 409 | `RESOURCE_ALREADY_EXISTS`, `RESOURCE_CONFLICT` |
| 410 | `RESOURCE_GONE` |
| 422 | `VALIDATION_FAILED`, `BUSINESS_RULE_VIOLATION`, `OPERATION_NOT_ALLOWED` |
| 429 | `RATE_LIMIT_EXCEEDED`, `QUOTA_EXCEEDED` |
| 500 | `INTERNAL_ERROR`, `DATABASE_ERROR`, `CONFIGURATION_ERROR` |
| 502 | `EXTERNAL_SERVICE_ERROR` |
| 503 | `DATABASE_UNAVAILABLE`, `EXTERNAL_SERVICE_UNAVAILABLE` |
| 504 | `EXTERNAL_SERVICE_TIMEOUT` |

`SpringError` holds what exists only through Spring or the HTTP protocol. A missing route is `ENDPOINT_NOT_FOUND`; missing data, also a `ResponseStatusException` with 404, is `RESOURCE_NOT_FOUND`. A wrong password, an unknown user and a locked, disabled or expired account all answer `INVALID_CREDENTIALS`.

| Status | Error names |
|--------|-------------|
| 400 | `BAD_REQUEST`, `PASSWORD_POLICY`, `MESSAGE_NOT_READABLE`, `MISSING_PARAMETER`, `TYPE_MISMATCH`, `BINDING_ERROR` |
| 401 | `CREDENTIALS_EXPIRED`, `COMPROMISED_PASSWORD` |
| 403 | `CSRF_ERROR` |
| 404 | `ENDPOINT_NOT_FOUND` |
| 405 | `METHOD_NOT_ALLOWED` |
| 406 | `NOT_ACCEPTABLE` |
| 413 | `PAYLOAD_TOO_LARGE` |
| 415 | `UNSUPPORTED_MEDIA_TYPE` |
| 501 | `NOT_IMPLEMENTED` |
| 503 | `SERVICE_UNAVAILABLE` |

A status without an error of its own is answered as `HTTP_<status>`.

### 5. Configuration

| Property | Default | Effect |
|----------|---------|--------|
| `guard4j.enabled` | `true` | everything on or off |
| `guard4j.level-overrides.<ERROR_NAME>` | – | severity of the log line, e.g. `guard4j.level-overrides.RESOURCE_NOT_FOUND=DEBUG` |
| `guard4j.include-debug-info` | `false` | adds exception class and message to `data.debug` (development only) |
| `guard4j.include-stack-trace` | `false` | adds the stack trace to `data.debug` (development only) |
| `guard4j.web.enabled` | `true` | `false`: no error handling, Boot's own applies |
| `guard4j.web.handler-order` | `-100` | order of Guard4j's `@RestControllerAdvice`; use a higher value to let your own advices go first |
| `guard4j.web.handle-spring-exceptions` | `true` | `false`: Guard4j's advice handles only `Guard4jException` and validation errors; everything else goes to your handlers and Spring's resolvers first, and what ends on `/error` is still rendered by Guard4j |
| `guard4j.observability.*` | | logging, metrics and context, see [observability](guard4j-spring/OBSERVABILITY.md#configuration) |

## Framework Support

| Framework | Status | Artifact |
|-----------|--------|----------|
| Spring Boot 4.x | ✅ Available | `guard4j-spring-boot-starter` |
| Quarkus | 💡 Planned | – |
| Micronaut | 💡 Planned | – |

## Requirements

- Java 21+
- Spring Boot 4.1+ (the starter uses Spring Boot 4 APIs, e.g. `org.springframework.boot.web.error.ErrorPage`)

## Build

```bash
mvn clean verify     # compiles, runs unit tests (Surefire) and *IT (Failsafe)
mvn clean install    # additionally installs the artifacts into ~/.m2
```

Verified with JDK 21 and JDK 25, Maven 3.9.

| Module | Package | Contents |
|--------|---------|----------|
| `guard4j-api` | `dev.guard4j` | `Guard4jError`, `CoreError`, `Guard4j`, `ObservableEvent`; `error/` (dimensions, `Guard4jException`, `HttpStatus`), `emitter/`, `observability/` (SPI) |
| `guard4j-spring` | `dev.guard4j.spring` | Spring Boot starter |

## Documentation

- [Architecture decisions](docs/ADRs.md) (each with a validation against the code)
- [Error definition guide](docs/guide/error-definition.md) (German)
- [Changelog](CHANGELOG.md)

## License

Apache License 2.0 - see [LICENSE](LICENSE) for details ([ADR-019](docs/adr/ADR-019-Apache-License.md)).

---

**Why Guard4j?** As an independent consultant since 2001 (Java/Spring since 2009), I've seen the same error handling mistakes in enterprise projects across many companies. Guard4j provides the production-grade error handling and observability that Java applications actually need.

Maintained by [Vadim Ferderer](https://ferderer.de).
