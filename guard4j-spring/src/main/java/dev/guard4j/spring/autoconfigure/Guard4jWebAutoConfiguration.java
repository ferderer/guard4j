package dev.guard4j.spring.autoconfigure;

import dev.guard4j.spring.api.ErrorLogger;
import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.spring.api.ErrorResolver;
import dev.guard4j.spring.internal.error.DebugInfo;
import dev.guard4j.spring.internal.error.Guard4jAccessDeniedHandler;
import dev.guard4j.spring.internal.error.Guard4jCatchAllExceptionHandler;
import dev.guard4j.spring.internal.error.Guard4jConstraintViolationHandler;
import dev.guard4j.spring.internal.error.Guard4jErrorController;
import dev.guard4j.spring.internal.error.Guard4jErrorHandling;
import dev.guard4j.spring.internal.error.Guard4jExceptionHandler;
import dev.guard4j.spring.internal.error.LevelCategoryErrorLogger;
import dev.guard4j.spring.internal.error.MicrometerErrorMetrics;
import dev.guard4j.spring.internal.error.SpringErrorResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.web.error.ErrorPage;
import org.springframework.boot.web.error.ErrorPageRegistrar;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Auto-configuration for Guard4j web exception handling.
 *
 * <p>Registers the exception handlers and the {@code /error} controller, entry points of the
 * one error path in {@link Guard4jErrorHandling}:
 * <ul>
 *   <li>{@link Guard4jExceptionHandler} and its companions — DispatcherServlet exceptions</li>
 *   <li>{@link Guard4jErrorController}  — ErrorPage redirects</li>
 * </ul>
 *
 * <p>A bean of the application replaces the default {@code ErrorResolver}, {@code ErrorLogger} or
 * {@code ErrorMetrics}; the default of the last one exists only with a {@code MeterRegistry}.
 *
 * <p>The response body is written by Spring MVC's message converters; the starter
 * has no direct Jackson dependency (ADR-007).
 */
@AutoConfiguration
@ConditionalOnClass(name = {
    "org.springframework.web.servlet.DispatcherServlet",
    "org.springframework.boot.web.error.ErrorPage",
    "org.springframework.boot.web.error.ErrorPageRegistrar",
    "org.springframework.boot.webmvc.error.ErrorController"
})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(name = "guard4j.web.enabled", havingValue = "true", matchIfMissing = true)
public class Guard4jWebAutoConfiguration {

    // ─── SPI Defaults ─────────────────────────────────────────────────────────

    @Bean
    @ConditionalOnMissingBean
    public ErrorResolver errorResolver() {
        return new SpringErrorResolver();
    }

    @Bean
    @ConditionalOnMissingBean
    public ErrorLogger errorLogger(Guard4jProperties properties) {
        return new LevelCategoryErrorLogger(properties.levelOverrides());
    }

    /** Only loaded with Micrometer on the classpath (optional dependency). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "io.micrometer.core.instrument.MeterRegistry")
    @ConditionalOnBean(type = "io.micrometer.core.instrument.MeterRegistry")
    static class ErrorMetricsConfiguration {

        @Bean
        @ConditionalOnMissingBean(ErrorMetrics.class)
        ErrorMetrics micrometerErrorMetrics(io.micrometer.core.instrument.MeterRegistry registry) {
            return new MicrometerErrorMetrics(registry);
        }
    }

    // ─── Error path ───────────────────────────────────────────────────────────

    /** Not replaceable (ADR-009): the beans above are. */
    @Bean
    Guard4jErrorHandling guard4jErrorHandling(
            ErrorResolver resolver,
            ErrorLogger logger,
            ObjectProvider<ErrorMetrics> metrics,
            Guard4jProperties properties) {
        return new Guard4jErrorHandling(resolver, logger, metrics.getIfAvailable(() -> ErrorMetrics.NONE),
            new DebugInfo(properties.includeDebugInfo(), properties.includeStackTrace()));
    }

    // ─── Handler & Controller ─────────────────────────────────────────────────

    // The concrete return types matter: Spring MVC reads the @ExceptionHandler methods from them.

    @Bean
    @ConditionalOnProperty(name = "guard4j.web.handle-spring-exceptions", havingValue = "true", matchIfMissing = true)
    public Guard4jCatchAllExceptionHandler guard4jExceptionHandler(Guard4jErrorHandling handling, Guard4jProperties properties) {
        return new Guard4jCatchAllExceptionHandler(handling, properties.web().handlerOrder());
    }

    @Bean
    @ConditionalOnProperty(name = "guard4j.web.handle-spring-exceptions", havingValue = "false")
    public Guard4jExceptionHandler guard4jExceptionHandlerWithoutCatchAll(Guard4jErrorHandling handling, Guard4jProperties properties) {
        return new Guard4jExceptionHandler(handling, properties.web().handlerOrder());
    }

    @Bean
    public Guard4jErrorController guard4jErrorController(Guard4jErrorHandling handling) {
        return new Guard4jErrorController(handling);
    }

    // ─── Error Pages ──────────────────────────────────────────────────────────

    @Bean
    public ErrorPageRegistrar guard4jErrorPageRegistrar() {
        return registry -> registry.addErrorPages(new ErrorPage("/error"));
    }

    /** Only loaded with Bean Validation on the classpath (optional dependency). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "jakarta.validation.ConstraintViolationException")
    static class ConstraintViolationConfiguration {

        @Bean
        Guard4jConstraintViolationHandler guard4jConstraintViolationHandler(Guard4jErrorHandling handling, Guard4jProperties properties) {
            return new Guard4jConstraintViolationHandler(handling, properties.web().handlerOrder());
        }
    }

    /** Only loaded with Spring Security on the classpath (ADR-010). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.security.access.AccessDeniedException")
    @ConditionalOnProperty(name = "guard4j.web.handle-spring-exceptions", havingValue = "true", matchIfMissing = true)
    static class AccessDeniedConfiguration {

        @Bean
        Guard4jAccessDeniedHandler guard4jAccessDeniedHandler(Guard4jErrorHandling handling, Guard4jProperties properties) {
            return new Guard4jAccessDeniedHandler(handling, properties.web().handlerOrder());
        }
    }
}
