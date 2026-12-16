package dev.guard4j.spring.autoconfigure;

import dev.guard4j.error.Severity;
import dev.guard4j.spring.error.Guard4jExceptionHandler;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;
import java.util.Map;

/**
 * Configuration properties for Guard4j Spring Boot integration.
 *
 * <p>All Guard4j configuration can be customized via application properties
 * using the {@code guard4j} prefix.
 *
 * <h2>Example Configuration:</h2>
 * <pre>{@code
 * guard4j:
 *   enabled: true
 *   include-debug-info: false
 *   include-stack-trace: false
 *
 *   observability:
 *     metrics-enabled: true
 *     metrics-prefix: "myapp"  # defaults to spring.application.name
 *     logging-enabled: true
 *     context:
 *       enabled: true
 *       include-trace-id: true
 *       include-user-id: true
 *       include-correlation-id: true
 *
 *   level-overrides:          # error name -> severity of its log line (ADR-014)
 *     TOKEN_EXPIRED: DEBUG
 *     RESOURCE_NOT_FOUND: DEBUG
 * }</pre>
 */
@ConfigurationProperties(prefix = "guard4j")
public record Guard4jProperties(
    @DefaultValue("true") boolean enabled,
    @DefaultValue("false") boolean includeDebugInfo,
    @DefaultValue("false") boolean includeStackTrace,
    Map<String, Severity> levelOverrides,
    Observability observability,
    Web web
) {

    public Guard4jProperties {
        if (observability == null) {
            observability = new Observability(true, true, null, true, true, null);
        }
    }

    /**
     * The prefix of all Guard4j meter names: {@code guard4j.observability.metrics-prefix} if set,
     * otherwise the application name (unless it is empty or the generic {@code application}),
     * otherwise {@code guard4j}.
     */
    public String effectiveMetricsPrefix(String applicationName) {
        var configured = observability.metricsPrefix();
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        if (applicationName != null && !applicationName.isBlank() && !"application".equals(applicationName.trim())) {
            return applicationName.trim();
        }
        return "guard4j";
    }

    /**
     * Get web configuration with default fallback.
     */
    public Web getWebOrDefault() {
        return web != null ? web : new Web(true, true, Guard4jExceptionHandler.DEFAULT_ORDER);
    }

    /**
     * Observability-related configuration.
     * 
     * @param enabled process events at all; false: emitted events are dropped
     * @param metricsEnabled enable metrics collection
     * @param metricsPrefix metric name prefix (defaults to application name)
     * @param loggingEnabled enable enhanced logging with MDC
     * @param includeMdc include MDC context in logs
     * @param context context extraction configuration
     */
    public record Observability(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean metricsEnabled,
        String metricsPrefix,
        @DefaultValue("true") boolean loggingEnabled,
        @DefaultValue("true") boolean includeMdc,
        Context context
    ) {
        public Observability {
            if (context == null) {
                context = Context.defaults();
            }
        }
    }

    /**
     * The context put into the MDC, under the keys {@code traceId}, {@code userId} and so on. Each record here must keep a
     * single constructor, otherwise Spring Boot does not bind it.
     *
     * @param enabled false: no context is extracted
     * @param customFields further values from the MDC, a request header or a request attribute
     */
    public record Context(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean includeTraceId,
        @DefaultValue("true") boolean includeUserId,
        @DefaultValue("true") boolean includeCorrelationId,
        @DefaultValue List<CustomField> customFields
    ) {
        public static Context defaults() {
            return new Context(true, true, true, true, List.of());
        }
    }

    /**
     * @param name   the key in the context
     * @param source where the value comes from
     * @param key    the MDC key, header or request attribute
     */
    public record CustomField(String name, FieldSource source, String key) {
        public CustomField {
            if (name == null || name.isBlank() || source == null || key == null || key.isBlank()) {
                throw new IllegalArgumentException("A custom context field needs a name, a source and a key");
            }
        }
    }

    public enum FieldSource { MDC, HEADER, ATTRIBUTE }

    /**
     * Web-specific configuration.
     * 
     * @param enabled enable web exception handling
     * @param handleSpringExceptions true: Guard4j's advice handles every exception; false: only
     *                               {@code Guard4jException} and validation errors, other exceptions go to
     *                               the application's handlers and Spring's resolvers first and are
     *                               rendered by the /error controller
     * @param handlerOrder order of Guard4j's {@code @RestControllerAdvice} (lower values = higher priority)
     */
    public record Web(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean handleSpringExceptions,
        @DefaultValue("-100") int handlerOrder
    ) {
    }
}