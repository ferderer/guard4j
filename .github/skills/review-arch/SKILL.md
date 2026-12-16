---
name: review-arch
description: "Review of domain logic, ADR consistency and minimalism"
disable-model-invocation: true
argument-hint: "[branch | all, default: current branch against main]"
---
Review the scope specified after the command from the point of view of domain logic, architecture decisions and
minimalism ("Nothing left to remove"). Empty argument: the current branch (`git diff main...HEAD` plus uncommitted
changes); a branch name: that branch against `main`; `all`: the whole repository. Change nothing, only read.

The yardstick is `docs/ADRs.md` with the ADRs in `docs/adr/`, `docs/guide/error-definition.md`, `README.md` and
`CLAUDE.md`.

Check:
1. Consistency with the decisions: does the code match the ADRs (orthogonal classification dimensions checked with
   `instanceof`, no fields on `Guard4jError`, emitter and record events, replaceable SPI beans, optional dependencies,
   `guard4j-api` without runtime dependencies, meters opt-in per component)? Where code and ADR differ, is the deviation
   listed in the ADR's Validation section, or does the ADR need rewriting (never "superseded")? Do README, module docs
   and CLAUDE.md still describe the code?
2. Test value: do the tests check real behaviour and invariants (response body and status, no leaked internals,
   metric names and tags, startup without optional dependencies) rather than implementation details or duplicated
   enumerations?
3. Radical simplification: where can abstractions, duplicated lists, configuration or special cases be removed
   entirely by a simpler structure? Interfaces with a single implementation outside the exceptions in CLAUDE.md?
4. Public API: before a release, what is exposed that should not be, because it cannot be removed afterwards without
   a breaking change?

List open product or design decisions explicitly as short questions.
