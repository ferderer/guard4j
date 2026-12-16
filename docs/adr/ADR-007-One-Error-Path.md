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

`Guard4jExceptionHandler` (`@RestControllerAdvice`) handles exceptions from controllers. A single `ErrorPage("/error")` routes everything else to `Guard4jErrorController`. Both share one implementation: resolve the error, log, count, serialize. Guard4j's controller replaces Spring Boot's `BasicErrorController`.

Applications are recommended to exclude Boot's `ErrorMvcAutoConfiguration`. Beside the controller it provides error attributes, the whitelabel view and its own registration of the error page, none of which Guard4j uses. The exclude is not required. It leaves only the container's error page when Guard4j's error handling is switched off. The path is `/error`; `spring.web.error.path` does not move it.

What an application can rely on:

* **The status is kept.** Exceptions that carry a status (`ErrorResponse`, `@ResponseStatus`) keep it and their headers, such as `Allow`. A status without an error of its own is answered as `HTTP_<status>`.
* **Failed input validation answers 422**, a request that cannot be read answers 400.
  Method constraints expose only the last property or parameter name; full paths stay in the log.
  Invalid return values are internal failures (500), not input errors.
* **Content negotiation applies**, so an application can render `ErrorResponse` as HTML. If no converter meets the `Accept` header, the response is JSON; it never turns into 406.
* **A failing logger or metrics bean** does not replace the response.
* **An application's own error wins**: a `Guard4jException` keeps its error whatever its cause is.

### Options not chosen

* **A servlet filter that writes the response itself** — needs its own JSON writer and a Jackson dependency, and the error page covers the same cases.
* **Guard4j switches off Boot's `ErrorMvcAutoConfiguration` itself** — a library can only do this out of sight, with an `AutoConfigurationImportFilter`, where nobody debugging the application would look for it.

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* Evidence: `Guard4jErrorHandling` and its subclasses in `guard4j-spring/src/main/java/dev/guard4j/spring/error/`; `Guard4jWebAutoConfiguration.guard4jErrorPageRegistrar`; tests `Guard4jExceptionHandlerIT.shouldReplaceBootsErrorControllerWithoutApplicationExclude`, `ErrorStatusIT`, `ErrorStatusWithoutBootErrorHandlingIT` (with the exclude), `SpringHttpContractIT`, `ErrorPathTest`, `ValidationResponseTest`.
