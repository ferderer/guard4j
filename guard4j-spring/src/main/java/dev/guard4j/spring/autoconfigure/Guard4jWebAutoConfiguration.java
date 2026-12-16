package dev.guard4j.spring.autoconfigure;

import dev.guard4j.spring.api.*;
import dev.guard4j.spring.error.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.web.error.ErrorPage;
import org.springframework.boot.web.error.ErrorPageRegistrar;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Auto-configuration for Guard4j web exception handling.
 *
 * <p>Registers the exception handlers and the {@code /error} controller, which share their
 * behaviour through {@code Guard4jErrorHandling}:
 * <ul>
 *   <li>{@link Guard4jExceptionHandler} and its companions — DispatcherServlet exceptions</li>
 *   <li>{@link Guard4jErrorController}  — ErrorPage redirects</li>
 * </ul>
 *
 * <p>All SPI beans are {@code @ConditionalOnMissingBean} — override any
 * of them in your application context to customize behaviour.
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
    public SeverityOverrides severityOverrides(Guard4jProperties properties) {
        return new SeverityOverrides(properties.levelOverrides());
    }

    @Bean
    @ConditionalOnMissingBean
    public ErrorResolver errorResolver() {
        return new SpringErrorResolver();
    }

    @Bean
    @ConditionalOnMissingBean
    public ErrorSerializer errorSerializer() {
        return new DefaultErrorSerializer();
    }

    @Bean
    @ConditionalOnMissingBean
    public ErrorLogger errorLogger(SeverityOverrides severities) {
        return new LevelCategoryErrorLogger(severities);
    }

    @Bean
    @ConditionalOnMissingBean(ErrorMetrics.class)
    public ErrorMetrics noopErrorMetrics() {
        return error -> {};
    }

    // ─── Handler & Controller ─────────────────────────────────────────────────

    // The concrete return types matter: Spring MVC reads the @ExceptionHandler methods from them.

    @Bean
    @ConditionalOnProperty(name = "guard4j.web.handle-spring-exceptions", havingValue = "true", matchIfMissing = true)
    public Guard4jCatchAllExceptionHandler guard4jExceptionHandler(
            ErrorResolver resolver,
            ErrorLogger logger,
            ErrorMetrics metrics,
            ErrorSerializer serializer,
            Guard4jProperties properties) {
        return new Guard4jCatchAllExceptionHandler(resolver, logger, metrics, serializer,
            debugInfo(properties), properties.getWebOrDefault().handlerOrder());
    }

    @Bean
    @ConditionalOnProperty(name = "guard4j.web.handle-spring-exceptions", havingValue = "false")
    public Guard4jExceptionHandler guard4jExceptionHandlerWithoutCatchAll(
            ErrorResolver resolver,
            ErrorLogger logger,
            ErrorMetrics metrics,
            ErrorSerializer serializer,
            Guard4jProperties properties) {
        return new Guard4jExceptionHandler(resolver, logger, metrics, serializer,
            debugInfo(properties), properties.getWebOrDefault().handlerOrder());
    }

    @Bean
    public Guard4jErrorController guard4jErrorController(
            ErrorResolver resolver,
            ErrorLogger logger,
            ErrorMetrics metrics,
            ErrorSerializer serializer,
            Guard4jProperties properties) {
        return new Guard4jErrorController(resolver, logger, metrics, serializer, debugInfo(properties));
    }

    private static DebugInfo debugInfo(Guard4jProperties properties) {
        return new DebugInfo(properties.includeDebugInfo(), properties.includeStackTrace());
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
        Guard4jConstraintViolationHandler guard4jConstraintViolationHandler(
                ErrorResolver resolver,
                ErrorLogger logger,
                ErrorMetrics metrics,
                ErrorSerializer serializer,
                Guard4jProperties properties) {
            return new Guard4jConstraintViolationHandler(resolver, logger, metrics, serializer,
                debugInfo(properties), properties.getWebOrDefault().handlerOrder());
        }
    }

    /** Only loaded with Spring Security on the classpath (ADR-010). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.security.access.AccessDeniedException")
    @ConditionalOnProperty(name = "guard4j.web.handle-spring-exceptions", havingValue = "true", matchIfMissing = true)
    static class AccessDeniedConfiguration {

        @Bean
        Guard4jAccessDeniedHandler guard4jAccessDeniedHandler(
                ErrorResolver resolver,
                ErrorLogger logger,
                ErrorMetrics metrics,
                ErrorSerializer serializer,
                Guard4jProperties properties) {
            return new Guard4jAccessDeniedHandler(resolver, logger, metrics, serializer,
                debugInfo(properties), properties.getWebOrDefault().handlerOrder());
        }
    }

    /**
     * Only loaded with Micrometer on the classpath. Declared before the no-op bean in the
     * enclosing class is evaluated, because member classes are processed first.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "io.micrometer.core.instrument.MeterRegistry")
    static class MicrometerErrorMetricsConfiguration {

        @Bean
        @ConditionalOnMissingBean(ErrorMetrics.class)
        @ConditionalOnBean(type = "io.micrometer.core.instrument.MeterRegistry")
        @ConditionalOnProperty(name = "guard4j.observability.metrics-enabled", havingValue = "true", matchIfMissing = true)
        ErrorMetrics errorMetrics(
                io.micrometer.core.instrument.MeterRegistry registry,
                Guard4jProperties properties,
                @Value("${spring.application.name:guard4j}") String appName) {
            return new MicrometerErrorMetrics(registry, properties.effectiveMetricsPrefix(appName));
        }
    }
}
