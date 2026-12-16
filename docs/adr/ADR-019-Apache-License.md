---
status: accepted
date: 2026-11-08
origin: user
---

# ADR-019 — Apache License 2.0

## Context and Problem Statement

Guard4j is meant for enterprise projects, where a legal department reviews the license before a library is approved.

## Considered Options

* Apache License 2.0 (chosen)
* MIT License

## Decision Outcome

Guard4j is licensed under the Apache License 2.0.

Rationale: it grants patent rights explicitly, ends them for whoever sues over patents, and puts contributions under the same terms (§5). Spring and Micrometer, which Guard4j builds on, use the same license.

### Options not chosen

* **MIT License** — shorter, but says nothing about patents.

### Consequences

* Whoever distributes Guard4j keeps the license text and marks changed files (§4).

## Validation

* Classification: **implemented**
* Date: 2026-12-13
* Evidence: `LICENSE`; `<licenses>` in `pom.xml`; section "License" in `README.md`.
