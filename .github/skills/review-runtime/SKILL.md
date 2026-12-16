---
name: review-runtime
description: "Review by execution - integration, concurrency, edge cases"
disable-model-invocation: true
argument-hint: "[branch | all, default: current branch against main]"
---
Review the scope specified after the command by actually running things: tests, small throwaway applications that
use the starter, JDK 21 and JDK 25. Empty argument: the current branch (`git diff main...HEAD` plus uncommitted
changes); a branch name: that branch against `main`; `all`: the whole repository. How to build and test is in
`README.md` and `CLAUDE.md`. Probe code stays outside the repository.

Check specifically:
1. Integration: startup with and without each optional dependency (Micrometer, Actuator, Spring Security, Bean
   Validation), in a non-web application, with `guard4j.*` switches off, with user-defined SPI beans, and next to the
   application's own `@ExceptionHandler`s and security filter chain.
2. Error paths: exceptions from controllers, filters and async requests, committed responses, unknown routes, broken
   request bodies; status, headers and body; no internals or secrets in responses or logs.
3. Edge cases and concurrency: `null` and hostile values in exception data and event fields, a failing SPI bean,
   recursion through the error path, caches and MDC under parallel requests, repeated application contexts in one JVM.

Report only reproduced or concretely evidenced defects with reproducible proof, and end with a short release verdict.
