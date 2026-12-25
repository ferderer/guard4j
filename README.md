# Guard4j
*– Guard4j events describe what happens in your domain, not how you measure it.*

Error handling and observability for Java applications: a small framework-agnostic core (`guard4j-api`) without runtime dependencies, plus a Spring Boot starter.

**Documentation: [guard4j.dev](https://guard4j.dev)**

```xml
<dependency>
    <groupId>dev.guard4j</groupId>
    <artifactId>guard4j-spring-boot-starter</artifactId>
    <version>1.0.0</version>
</dependency>
```

All meters are named `guard4j.*`. The service they come from is a tag, set once for every meter of the application:

```properties
management.metrics.tags.application=${spring.application.name}
```

Spring Boot also switches all of them off:

```properties
management.metrics.enable.guard4j=false
```

## Build

```bash
mvn clean verify     # compiles, runs unit tests (Surefire) and *IT (Failsafe)
mvn clean install    # additionally installs the artifacts into ~/.m2
```

| Module | Package | Contents |
|--------|---------|----------|
| `guard4j-api` | `dev.guard4j` | `Guard4jError`, `CoreError`, `ObservableEvent`; `error/` (dimensions, `Guard4jException`, `HttpStatus`), `emitter/`, `observability/` (SPI) |
| `guard4j-spring` | `dev.guard4j.spring` | Spring Boot starter |
| `guard4j-archunit` | `dev.guard4j.archunit` | `Guard4jRules` for the tests of an application |
| `public/` | | the website [guard4j.dev](https://guard4j.dev) |

- [Architecture decisions](docs/ADRs.md), each with a validation against the code
- [Changelog](CHANGELOG.md)

## License

Apache License 2.0 - see [LICENSE](LICENSE) for details ([ADR-019](docs/adr/ADR-019-Apache-License.md)).

---

**Why Guard4j?** As an independent consultant since 2001 (Java/Spring since 2009), I've seen the same error handling mistakes in enterprise projects across many companies. Guard4j provides the production-grade error handling and observability that Java applications actually need.

Maintained by [Vadim Ferderer](https://ferderer.de).
