---
status: accepted
date: 2026-12-24
origin: user
---

# ADR-021 — The application is a tag, not part of the meter name

## Context and Problem Statement

Several services write to the same metric store, and a series must show which service it comes from. The service can be in the name of the meter or in a tag.

## Considered Options

* Fixed names under `guard4j`, the application as a tag (chosen)
* The application name as the prefix of the names
* A property for the prefix
* A property of Guard4j to switch the meters off

## Decision Outcome

Every meter of the library is named `guard4j.*`. There is no property for the prefix. The application is the tag `application`, which Spring Boot adds to all meters:

```properties
management.metrics.tags.application=${spring.application.name}
```

The fixed prefix is also the switch: `management.metrics.enable.guard4j=false`, a property of Spring Boot, turns off every meter under `guard4j`, whoever records it. Guard4j has no property of its own for that. The default `EventMetrics` and `ErrorMetrics` beans exist if there is a `MeterRegistry`, the latter only where Guard4j handles the errors of a web application; beans of the application are always called.

Rationale: one query, one dashboard and one alert work for every service, and `sum by (application)` compares them. The tag is on the meters of the JVM and of Spring as well, so all metrics are filtered in the same way.

### Options not chosen

* **The application name as the prefix** — each service has names of its own, so every dashboard and alert is copied per service, and renaming the application breaks them.
* **A property for the prefix** — the same, configured by hand. Adding a property later breaks nothing; removing one does.

* **A property of Guard4j to switch the meters off** — a second way to do what Spring Boot does, and it has to decide whether it also silences beans of the application.

### Consequences

* Without the tag, the series of two services can only be told apart by what the scraper adds, such as `job` or `instance`.

## Validation

* Classification: **implemented**
* Date: 2026-12-24
* Evidence: the names in `MicrometerEventMetrics`, `EventMeters` and `MicrometerErrorMetrics`; `Guard4jProperties` has neither a prefix nor a switch for metrics; tests `ActuatorMetricsIT.theApplicationTagReachesEveryGuard4jMeter`, `ActuatorMetricsIT.springBootSwitchesOffEveryMeterUnderGuard4j`, `MetricsBeansIT`.
