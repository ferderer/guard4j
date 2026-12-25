---
status: accepted
date: 2026-05-15
origin: user
---

# ADR-007 — One error path: exception handler and /error controller

## Context and Problem Statement

A `@RestControllerAdvice` sees only exceptions from controllers. Exceptions in servlet filters and errors set directly on the response (`sendError`) bypass it, but clients should get the same kind of response.

## Considered Options

* A catch-all `ErrorPage` and an `ErrorController` next to the advice, with shared logic (chosen)
* A servlet filter that writes the response itself
* Guard4j switches off Boot's `ErrorMvcAutoConfiguration` itself

## Decision Outcome

`Guard4jExceptionHandler` (`@RestControllerAdvice`) handles exceptions from controllers. A single `ErrorPage("/error")` routes everything else to `Guard4jErrorController`. Both share one implementation: resolve the error, log, count, build the `ErrorResponse`. Guard4j's controller replaces Spring Boot's `BasicErrorController`.

Applications are recommended to exclude Boot's `ErrorMvcAutoConfiguration`. Beside the controller it provides error attributes, the whitelabel view and its own registration of the error page, none of which Guard4j uses. The exclude is not required. It leaves only the container's error page when Guard4j's error handling is switched off. The path is `/error`; `spring.web.error.path` does not move it.

What an application can rely on:

* **The status is kept.** Exceptions that carry a status (`ErrorResponse`, `@ResponseStatus`) keep it and their headers, such as `Allow`. Which error stands for a status is in ADR-005; one without an error is answered as `HTTP_<status>`. General exceptions such as `IOException` are not mapped, so a subclass with `@ResponseStatus` keeps its status.
* **Failed input validation answers 422**, a request that cannot be read answers 400.
  Each field has the path the client sent (ADR-008); the full path of a violation, with the method, stays in the log.
  A violation that concerns no parameter, such as an invalid return value or an object the application
  validated itself, is an internal failure (500), not an input error, in a controller as on `/error`.
  The `ErrorResolver` decides on every path, also one of the application; the `fields` come from the exception,
  whichever error the resolver gives it.
* **Content negotiation applies**, so an application can render `ErrorResponse` as HTML. If no converter meets the `Accept` header, the response is JSON; it never turns into 406.
* **A failing logger or metrics bean** does not replace the response.
* **An application's own error wins**: a `Guard4jException` keeps its error whatever its cause is.

### Options not chosen

* **A servlet filter that writes the response itself** — needs its own JSON writer and a Jackson dependency, and the error page covers the same cases.
* **Guard4j switches off Boot's `ErrorMvcAutoConfiguration` itself** — a library can only do this out of sight, with an `AutoConfigurationImportFilter`, where nobody debugging the application would look for it.

## Validation

* Classification: **implemented**
* Date: 2026-12-25
* Evidence: the bean `Guard4jErrorHandling` and the entry points that delegate to it in `guard4j-spring/src/main/java/dev/guard4j/spring/internal/error/`; `Guard4jWebAutoConfiguration.guard4jErrorPageRegistrar`; tests `Guard4jExceptionHandlerIT.shouldReplaceBootsErrorControllerWithoutApplicationExclude`, `ErrorStatusIT`, `ErrorStatusWithoutBootErrorHandlingIT` (with the exclude), `SpringHttpContractIT`, `SpringErrorIT.subclassesOfGeneralExceptionsKeepTheirStatus`, `SpringHttpContractIT.aViolationWithoutAParameterIsInternalInAController`, `SpringHttpContractIT.aViolationWithoutAParameterIsInternalOnTheErrorPage`, `ErrorPathTest`, `ValidationResponseTest`, `ValidationEntryPointsTest` (the same exception through the handlers and `/error`, with the default resolver and one of the application).
