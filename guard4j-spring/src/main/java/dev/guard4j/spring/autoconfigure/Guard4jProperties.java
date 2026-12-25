package dev.guard4j.spring.autoconfigure;

import dev.guard4j.error.Severity;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;
import java.util.Map;

/**
 * Configuration properties for Guard4j Spring Boot integration.
 *
 * <p>All Guard4j configuration can be customized via application properties
 * using the {@code guard4j} prefix. {@code @DefaultValue} is the only place for a default; on a nested
 * record it means the defaults of that record.
 *
 * <h2>Example Configuration:</h2>
 * <pre>{@code
 * guard4j:
 *   enabled: true
 *   include-debug-info: false
 *   include-stack-trace: false
 *
 *   observability:
 *     context:
 *       enabled: true
 *       custom-fields:
 *         - name: tenantId
 *           source: header
 *           key: X-Tenant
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
    @DefaultValue Map<String, Severity> levelOverrides,
    @DefaultValue Observability observability,
    @DefaultValue Web web
) {

    /**
     * Observability-related configuration.
     * 
     * @param enabled process events at all; false: emitted events are dropped
     * @param context context extraction configuration
     */
    public record Observability(
        @DefaultValue("true") boolean enabled,
        @DefaultValue Context context
    ) {}

    /**
     * The context put into the MDC, under the keys {@code traceId}, {@code userId} and so on. Each record here must keep a
     * single constructor, otherwise Spring Boot does not bind it.
     *
     * @param enabled false: no context is extracted
     * @param customFields further values from the MDC, a request header or a request attribute
     */
    public record Context(
        @DefaultValue("true") boolean enabled,
        @DefaultValue List<CustomField> customFields
    ) {}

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
    ) {}
}
