---
name: review-contracts
description: "Static review of contracts, hot-path cost and dead code"
disable-model-invocation: true
argument-hint: "[branch | all, default: current branch against main]"
---
Review the scope specified after the command statically and exhaustively: no tests, no running application.
Empty argument: the current branch (`git diff main...HEAD` plus uncommitted changes); a branch name: that branch
against `main`; `all`: the whole repository. Change nothing, only read.

Focus on:
1. Contracts across boundaries, documentation against code: the response body (`ErrorResponse`, ADR-008) against
   README and guide; `guard4j.*` properties in `Guard4jProperties`, `@ConditionalOnProperty` and the docs; meter names
   and tags against `guard4j-spring/OBSERVABILITY.md` and ADR-016; MDC keys and log format against
   `OBSERVABILITY.md`; every code example in the docs and in Javadoc compiles against the current API;
   the conditions of the auto-configuration against the optional and `provided` dependencies in the POMs.
2. Hot path: repeated reflection, allocation or lookups per request or per event, work that is done although logging or
   metrics are off, unbounded caches and tag values.
3. Strictly "Nothing left to remove": dead code, unused properties, parameters and dependencies, discarded values,
   commented-out blocks, TODOs and speculative architecture.

Format the result as a compact checklist sorted by file and line, with no introductory filler.
