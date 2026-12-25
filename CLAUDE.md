# Guard4j

Guard4j is a framework-agnostic Java library for production-grade error handling and business-event observability: a minimal API module (`guard4j-api`) plus a Spring Boot starter (`guard4j-spring`) and architecture rules for the tests of applications (`guard4j-archunit`). Errors are type-safe enums classified along orthogonal dimensions; events produce both Micrometer metrics and structured SLF4J logs.

## Principle: nothing left to remove

Something is finished when nothing more can be left out.

1. Every module, dependency, property, meter and public type needs a reason today. "Maybe later" is not one.
2. Remove before adding. Whatever can be removed without breaking a test or an ADR is removed.
3. No speculative architecture: no interface with a single implementation. Exceptions: what applications or adapters
   are meant to implement or replace (the classification dimensions, the SPI interfaces in `guard4j-api/observability`
   and `guard4j-spring/api`).
4. One solution per problem: one way to raise an error, to emit an event, to configure something.
5. Every new dependency is justified in an ADR: what for, what it costs, why the JDK or an existing dependency is not
   enough. `guard4j-api` has no runtime dependencies; optional dependencies of the starter stay optional.
6. Measure, don't guess. Claims about performance are measured, never estimated.
7. No dead code, no commented-out blocks, no TODOs. Comments explain the why, never the what.
8. When in doubt, the solution with less code, fewer parts and less configuration wins.
9. A published API is a promise: what is public after a release can only be removed with a breaking change.

## Build and test

Verified on 2026-12-24 with JDK 21.0.13 and JDK 25 (Zulu), Maven 3.9.16:

```bash
mvn clean verify                      # all modules: unit tests (Surefire) + *IT (Failsafe)
mvn -pl guard4j-api clean verify      # API only
mvn -pl guard4j-spring -am verify     # starter incl. the API it depends on
mvn verify -Dspring-boot.version=4.2.0 # against a newer Spring Boot than the baseline 4.1.3
mvn clean verify sonar:sonar          # Sonar analysis with the JaCoCo reports; needs sonar.host.url and a token
```

`maven.compiler.release` is 21; JDK 21 must keep working. Tests named `*IT` run in `verify`, not in `test`.

## Layout

| Path | Contents |
|------|----------|
| `pom.xml` | parent `dev.guard4j:guard4j-parent:1.0.1`, plugin versions in `pluginManagement` |
| `guard4j-api/src/main/java/dev/guard4j/` | `Guard4jError`, `CoreError`, `ObservableEvent`, `MetricTag`, `Measured` |
| `…/dev/guard4j/error/` | `Categorizable`, `Category`, `Severable`, `Severity`, `WebError`, `HttpStatus`, `Guard4jException`, `FieldError` |
| `…/dev/guard4j/emitter/` | `Emitter` (final, class-based) |
| `…/dev/guard4j/observability/` | SPI for adapters: `ObservabilityProcessor`, `ContextExtractor` |
| `guard4j-spring/src/main/java/dev/guard4j/spring/` | `api/` (what applications implement or render: SPI interfaces, `ErrorResponse`), `error/` (`SpringError`), `autoconfigure/`, `internal/error/` and `internal/observability/` (everything else); only `api/` and `error/` are supported Java API (ADR-022) |
| `guard4j-archunit/src/main/java/dev/guard4j/archunit/` | `Guard4jRules` (ArchUnit), for the tests of applications; fixtures in `src/test/java/fixtures/` |
| `docs/ADRs.md`, `docs/adr/` | index of the ADRs by level; MADR decisions, each with a `## Validation` section against the code |
| `docs/guide/claude-md-block.md` | the rules for errors that an application pastes into its `CLAUDE.md` (German); the one source of these rules |
| `public/` | the website guard4j.dev and the only user documentation; static, the VPS serves it from the latest release tag |
| `compose.yaml` | serves `public/` at http://localhost:8080 (`docker compose up`) |
| `.claude/commands/` | `/review-arch`, `/review-contracts`, `/review-runtime`, `/rebase-main` |

## Current state

The API uses a minimal core error interface `Guard4jError` (name, message, derived kebab-case `code()`). Each classification dimension has its own interface: `Categorizable` (`isRetryable()` derived from `Category`), `Severable` (`Severity` TRACE…FATAL) and `WebError` (`httpStatus()`), all in `dev.guard4j.error` (ADR-001). `Guard4jException` accepts only a `Guard4jError`, is open for subclasses of the application and has two final channels for context: `expose(key, value)` to the client (only `String`, `Number`, `Boolean`, `Enum`, `Record` and collections of these) and `log(key, value)` to the log line only, plus `field(code, path)` for validation errors (ADR-020). Events are emitted through `Emitter.of(Class)` → the processor set by the adapter (ADR-012). The Java package and the Maven `groupId` are `dev.guard4j`.

The Spring Boot starter (Spring Boot 4 only, it uses `org.springframework.boot.web.error.*`) has three replaceable SPI beans (`ErrorResolver`, `ErrorLogger`, `ErrorMetrics`) and one internal bean, `Guard4jErrorHandling`, with the error path for the `@RestControllerAdvice` handler and the `/error` controller, reached through a single `ErrorPage("/error")` (ADR-009, ADR-007). Guard4j replaces Boot's `BasicErrorController` itself (`Guard4jErrorController` implements Boot's `ErrorController`, the auto-configuration runs before `ErrorMvcAutoConfiguration`). `SpringErrorResolver` maps Spring MVC, validation and persistence exceptions by exact class name (asked for the class and each superclass, cached per class), plus the concrete Spring Security exceptions to grouped values such as `INVALID_CREDENTIALS` and `ACCESS_DENIED` (ADR-011). Unknown users and locked, disabled or expired accounts answer `INVALID_CREDENTIALS` too, so users cannot be enumerated. Only a JWT that failed for no other reason than its expiry is `TOKEN_EXPIRED` (`JwtExpiry`); every other rejected token is `INVALID_CREDENTIALS`. `spring-security-core` and `spring-security-oauth2-jose` are provided and optional; the other Security modules are test dependencies only.

Planned: Quarkus and Micronaut modules, a logging-format property (console/JSON) and a sample application (FinStream). Applications use Guard4j as a dependency; what they show flows back into the library.

Spring Boot 3 is not supported.

## Conventions and constraints

- Never use `*Impl` class names; use embedded records or descriptive names instead.
- Interface methods have no get prefix (`category()`, `severity()`, `message()`) so that records and enums satisfy them automatically.
- Error enums implement only the classification dimensions they need (`Guard4jError`/`WebError` plus `Categorizable` plus `Severable`). Never add fields to the core `Guard4jError`; add a new dimension interface or category instead. `isRetryable()` is derived from `Category`. `SYSTEM` is only for transient infrastructure failures (retryable); bugs, misconfiguration and missing features are `INTERNAL` (not retryable, ADR-002).
- Handlers must check dimensions with `instanceof`, never cast blindly (ADR-001).
- `Guard4jException` accepts only a `Guard4jError`: no String message or HttpStatus constructors. Context goes through `expose(key, value)` (client) or `log(key, value)` (log line only), never `expose(String, Object)`; validation errors through `field(code, path)` (ADR-020). Applications may derive from it; its channels are `final`, so a subclass adds constructors only, and no other `Throwable` carries a `Guard4jError`. The exception stays non-generic, because Java does not allow generic Throwable subclasses.
- The backend does not translate messages (no i18n in Guard4j). `message()` is a plain default String.
- Error catalogues split by meaning (ADR-005): `CoreError` has everything with a meaning beyond the framework, also when the library detects it (access denied → `CoreError.ACCESS_DENIED`); `SpringError` only what exists through Spring or HTTP. No name in both. Values a client need not tell apart are one value; the log line names the exception. Adding a value later is allowed, removing one is not: `error.name` is public contract.
- A status without a mapped exception: `SpringErrorResolver.forStatus` gives the `CoreError` if exactly one has the general meaning of the status, else the `SpringError` for the status itself (table in ADR-005); any other status, also 422, keeps its value through `HttpStatusError` (`HTTP_<status>`). Never answer a different status than the one that arrived.
- Validation: every entry point hands the exception to `Guard4jErrorHandling.processException`; the `ErrorResolver` classifies it, `ValidationErrors` is the only extraction of `fields` from an exception, and no handler names an error itself. 500 for violations that concern no parameter (return values, objects the application validated itself), 422 for input validation (`@Valid`, `@Validated`), 400 for requests that cannot be read (ADR-007). The response status always comes from the error's `httpStatus()`.
- `ErrorResponse` contains only `timestamp`, `status`, `error`, `data` and `fields`. No RFC 7807/ProblemDetail. It is built in the error path, not by a bean. `error` is always an object with the dimensions a client acts on, without `severity` and `httpStatus` (`ErrorDimensions`); the path stays internal (ADR-008). Debug details go into `data.debug`, never into new fields. `data` is always an object and `fields` always an array, never `null`. A field's `path` is rendered once, by `FieldErrors` (container elements as `[index]`/`[key]`, relative to the validated object); the MVC handler follows the same form with Spring's own paths.
- Spring: the application needs no exclude, though excluding `ErrorMvcAutoConfiguration` is recommended (ADR-007); Guard4j registers a single catch-all `ErrorPage("/error")` and makes `BasicErrorController` back off. `Guard4jExceptionHandler` (Guard4j and validation exceptions), `Guard4jCatchAllExceptionHandler` (adds all other exceptions, default) and `Guard4jErrorController` are entry points that delegate to the bean `Guard4jErrorHandling`. Test applications must not component-scan the library's packages.
- Spring SPI beans have defaults that can be overridden via `@ConditionalOnMissingBean`. The whole feature is switched with `guard4j.enabled` (default true).
- Micrometer is an optional dependency. Only `MicrometerEventMetrics` and `MicrometerErrorMetrics` reference it, and their beans each sit in a nested configuration, next to what calls them (`ObservabilityConfiguration` and `Guard4jWebAutoConfiguration`), with `@ConditionalOnClass` and `@ConditionalOnBean` for the `MeterRegistry`; there is no property for metrics, `management.metrics.enable.guard4j=false` switches the meters off (ADR-021), and beans of the application are always called. Without a bean `EventMetrics.NONE` and `ErrorMetrics.NONE` apply, no no-op beans (never put Micrometer types into the signatures of the main auto-configuration classes). The processor needs only SLF4J, so events are logged without a `MeterRegistry`. `Guard4jAutoConfiguration` runs after Boot's metrics auto-configuration.
- Bean Validation is an optional dependency (`spring-boot-starter-webmvc` does not bring it): only `Guard4jConstraintViolationHandler`, `ConstraintViolations` (used by the error path if the class is present, see `ValidationErrors`) and `FieldErrors` in `spring/api` reference it, the handler registered behind `@ConditionalOnClass` and ordered one step before `Guard4jExceptionHandler`.
- Keep Spring's HTTP contract: after its explicit mapping by class name, `SpringErrorResolver` takes the status from Spring's `ErrorResponse` or `@ResponseStatus` (`forStatus`; only Spring's exception for a missing route is `ENDPOINT_NOT_FOUND`), and `Guard4jErrorHandling` copies `ErrorResponse.getHeaders()` (e.g. `Allow`). Do not grow the class-name catalogue for exceptions that carry their own status or map like a superclass (`ExceptionMappingTest` lists every known exception with its answer), and do not map general exceptions (`IOException`, `PersistenceException`): that takes the status from their subclasses.
- Spring Security is an optional dependency. Only `SecurityContextUserIdSource` and `Guard4jAccessDeniedHandler` reference its core (besides the class names in `SpringErrorResolver`), and their beans sit behind `@ConditionalOnClass`; only `JwtExpiry` references `spring-security-oauth2-jose`; other classes go through `UserIdSource` (ADR-010).
- The handlers never swallow what Spring Security has to see: access denied for an anonymous user is rethrown.
- Error responses keep their status. Content negotiation applies (applications render `ErrorResponse` as HTML); if no converter meets `Accept`, they are JSON. Failing logger or metrics beans must not replace them.
- Error names, the logger `dev.guard4j.errors` of the error line (a fixed name, never the class name), meter names and tags, MDC keys and properties are contract like the Java API: add, never change or remove (ADR-022).
- Severity: only the `ErrorLogger` uses it, through `SeverityOverrides.severityOf(error)` (honours `guard4j.level-overrides`), never `Severable.severity()` directly.
- Business events are dedicated records with typed fields that implement `ObservableEvent`. They are emitted through a class-specific static `Emitter` from `Emitter.of(Class)`, never via Map data or factory methods.
- Event logs: `Guard4j event: <type> {field=value, …}` from the record components (`EventFields`), the type also as MDC `guard4j.event.type`, the fields as `guard4j.event.data.<field>`; time, level and application name come from the logging itself. MDC values set before are restored afterwards.
- `ObservableEvent`: the processor derives the event type from the class name in kebab-case. `metric()` is an int with default 1, where 0 means no metric. The severity comes from the emitter method.
- Events, `ObservabilityProcessor` and `Emitter` are for business events only; the library emits none. A handled error is one log line (`ErrorLogger`, exception type in it, no message for client errors) and one count (`ErrorMetrics`), never an event (ADR-014).
- Request context reaches logs through the MDC (`ContextMdcFilter`, values from `ContextExtractor`, never overwriting); the `ErrorLogger` knows nothing about it. `userId` never comes from a request header.
- Meter names are fixed under `guard4j` (ADR-021; the service is the tag `application`, from `management.metrics.tags`): `guard4j.events` (counter, `event_type`, `level`; `level` values are lower case in every meter; warnings and errors are the series with `level` warn/error), `guard4j.http.errors` (the only error counter: `error`, `status`, `category` (`NONE` without category); low cardinality only, never paths or user IDs). Events with `@MetricTag`/`@Measured` components also get own meters `guard4j.event.<event type>[.<component>]`, a namespace the shared meters cannot enter (tags: the `@MetricTag` components plus `level`; `level`, `le` and `quantile` are reserved, a fixed list of the library and not a reproduced exporter rule, checked in `EventMeters` only, with a warning that names class and component; tags only enums and booleans; a timer only for a `@Measured Duration`; measurements non-negative; a name that another event class uses with other tag keys or for another meter type is refused once, with a message that names both classes; how a registry exports a name is not checked otherwise; ADR-016). No timers without a measured duration. Counts per entity are analytics and stay out of Guard4j. An event with `metric() <= 0` produces no meter. Every series of a meter has the same tag keys (Prometheus). No own meter caches; Micrometer returns the existing meter.
- An application's `ObservabilityProcessor` or `ContextExtractor` bean replaces the default. The starter must start without a web stack: servlet types are only referenced in `CurrentRequest` and the web auto-configuration.
- A record bound from properties has exactly one constructor, otherwise Spring Boot silently binds nothing. Defaults are only in `@DefaultValue`, also on nested records (`Guard4jPropertiesTest`).
- Build observability directly on Micrometer and SLF4J, with no direct VictoriaMetrics/VictoriaLogs export. Context enrichment is done in the framework adapters, not in the API.
- `SpringErrorResolver` does not map generic `java.lang` exceptions (`IllegalArgumentException`, `IllegalStateException`, `UnsupportedOperationException`, `SecurityException`): they stay 500. Client errors are thrown as `Guard4jException`.
- Trace ID: MDC and headers `traceId`/`trace_id`/`X-Trace-Id`/`traceid`, then the W3C `traceparent` header. Never a span ID.
- Technical errors are defined once, platform-wide. Domain errors are defined per bounded context.
- Maven: declare plugin versions directly in `pluginManagement`, not as properties. Java 21 (`maven.compiler.release`), UTF-8.
- Spring configuration metadata is generated by `spring-boot-configuration-processor`; do not add a hand-written `META-INF/spring-configuration-metadata.json`.
- No secrets in Git, not even in tests or examples.
- One source per statement: user documentation lives only in `public/`, decisions only in the ADRs. The README points
  to guard4j.dev. Javadoc and comments describe their own element and link there instead of repeating it.
- New decisions that matter to users of the library go to `docs/adr/` as `ADR-NNN-Title.md` with the next free number, in MADR format with `origin` (`user`, `joint`, `code`) and a `## Validation` section, and into their level in `docs/ADRs.md`. An ADR states the decision as it is today: rewrite or delete, never "superseded". Conventions for working on the library itself belong here, not in an ADR.

## Key decisions

See `docs/ADRs.md` for all ADRs. The ones to know first:

- [ADR-001](docs/adr/ADR-001-Classification-Dimensions.md): one interface per classification dimension
- [ADR-005](docs/adr/ADR-005-Error-Catalogues.md): `CoreError` and `SpringError` split by meaning
- [ADR-007](docs/adr/ADR-007-One-Error-Path.md): one error path, exception handler and `/error` controller
- [ADR-008](docs/adr/ADR-008-Error-Response.md): the error response
- [ADR-014](docs/adr/ADR-014-One-Log-Line-One-Counter.md): one log line and one counter per error
- [ADR-016](docs/adr/ADR-016-Event-Metrics.md): event metrics are opt-in; analytics is out of scope
- [ADR-020](docs/adr/ADR-020-Client-Data-and-Log-Context.md): `expose` to the client, `log` to the log line
- [ADR-021](docs/adr/ADR-021-Application-Tag.md): meters are named `guard4j.*`, the application is a tag
- [ADR-022](docs/adr/ADR-022-Supported-Java-API.md): the supported Java API and the operational contract

## Release

Once: the namespace `dev.guard4j` verified in the Central Portal (needs the domain `guard4j.dev`), a user token as
server `central` in `~/.m2/settings.xml`, a GPG key published to a key server.

1. Date the version in `CHANGELOG.md`, run the tests on JDK 21 and 25 and with the newest Spring Boot, merge to `main`.
2. `mvn -Prelease clean deploy` uploads to the Central Portal; check the deployment there and publish it.
3. `git tag -s v1.0.0 && git push origin v1.0.0`, then a GitHub release with the changelog entry.

## Git

- **One branch per work package, always from current `main`:** `git fetch origin && git switch -c
  <initials>/<topic> origin/main`. Never branch off another feature branch, never merge `main` into the branch.
- **Stay current by rebasing:** `git fetch origin && git rebase origin/main`. Resolve conflicts in your own branch,
  not in `main`.
- **Review fixes go into the same branch and PR,** not a new branch. Each fix is a `git commit --fixup <sha>` on the
  commit it concerns; before pushing, `git rebase -i --autosquash origin/main`.
- **Pushing:** first push with `git push -u origin HEAD`, after a rebase only `git push --force-with-lease`. Never
  `--force`, never to `main` or someone else's branch.
- **Shortcut:** `/rebase-main` does fetch, rebase with autosquash and the safe push in one step.
- **Commits:** few, self-contained commits; each one builds and is green. The message is in English and says what
  changes and why. No "wip", "first try", "fix". What is not in the diff is not in the message.
- **Pull request:** one topic per PR. Before the PR run `mvn verify` and `/review-arch`, `/review-contracts`,
  `/review-runtime`; fix the findings or justify them in the PR. Merged by squash, by the maintainer only. The branch
  is deleted afterwards.

## Knowledge base

The knowledge extracted from design conversations (decision records that are superseded or not implemented, ideas,
insights, history) is kept in the private repository `guard4j-internal` (workspace sibling, never published), together
with the provenance of every imported file.
