# Guard4j
*– Guard4j events describe what happens in your domain, not how you measure it.*

Error handling and observability for Java applications: a small framework-agnostic core (`guard4j-api`) without runtime dependencies, plus a Spring Boot starter.

**Documentation: [guard4j.dev](https://guard4j.dev)**

```xml
<dependency>
    <groupId>dev.guard4j</groupId>
    <artifactId>guard4j-spring-boot-starter</artifactId>
    <version>1.0.1</version>
</dependency>
```

An application bundles the dimensions of its errors in one interface and defines one subclass of `Guard4jException` with exactly four constructors: that interface and `CoreError`, each with and without a cause. The channels are final and stay the same. Further subclasses only where code catches them by type. This way the application throws only its own errors and the technical ones from `CoreError`: an incomplete error, which without `WebError` would silently be a 500 without `data` and `fields`, and `SpringError`, which only the library detects, do not compile ([guard4j.dev/errors](https://guard4j.dev/errors#throwing)).

```java
public interface ShopError extends WebError, Categorizable, Severable {}

public class AppException extends Guard4jException {
    public AppException(ShopError error) { super(error); }
    public AppException(ShopError error, Throwable cause) { super(error, cause); }
    public AppException(CoreError error) { super(error); }
    public AppException(CoreError error, Throwable cause) { super(error, cause); }
}

throw new AppException(OrderError.ORDER_NOT_FOUND).expose("orderId", orderId);
```

All meters are named `guard4j.*`. The service they come from is a tag, set once for every meter of the application:

```properties
management.metrics.tags.application=${spring.application.name}
```

Spring Boot also switches all of them off:

```properties
management.metrics.enable.guard4j=false
```

The rules for errors are checked by `Guard4jRules` from `dev.guard4j:guard4j-archunit` (test scope), in a plain JUnit test without a further dependency:

```java
class Guard4jRulesTest {
    @Test
    void followsTheRulesOfGuard4j() {
        var classes = new ClassFileImporter().importPackages("com.example");
        Guard4jRules.all().check(classes);
        Guard4jRules.noCauseIn("com.example.ki..").check(classes);
    }
}
```

or as fields, if the application also has `com.tngtech.archunit:archunit-junit5`:

```java
@AnalyzeClasses(packages = "com.example")
class Guard4jRulesTest {
    @ArchTest static final ArchRule guard4j = Guard4jRules.all();
    @ArchTest static final ArchRule ki = Guard4jRules.noCauseIn("com.example.ki..");
}
```

## Supported API

These packages, without their subpackages, change incompatibly only in a major version: `dev.guard4j`, `dev.guard4j.error`, `dev.guard4j.emitter`, `dev.guard4j.observability`, `dev.guard4j.spring.api`, `dev.guard4j.spring.error` and `dev.guard4j.archunit`. Everything else, such as `dev.guard4j.spring.autoconfigure` and `dev.guard4j.spring.internal`, is not API and can change in any version, even if it is `public`.

The same holds for what operation relies on: error names, the logger of the error line (`dev.guard4j.errors`), meter names and tags, MDC keys and the `guard4j.*` properties ([ADR-022](docs/adr/ADR-022-Supported-Java-API.md)).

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
