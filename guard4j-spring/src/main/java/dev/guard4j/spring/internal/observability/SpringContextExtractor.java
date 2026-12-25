package dev.guard4j.spring.internal.observability;

import dev.guard4j.spring.api.UserIdSource;
import dev.guard4j.spring.autoconfigure.Guard4jProperties;
import dev.guard4j.observability.ContextExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Spring Boot implementation of ContextExtractor that extracts context from
 * various Spring-specific sources including HTTP requests, a {@link UserIdSource}
 * (Spring Security, if present) and MDC. This class does not reference Spring Security.
 * 
 * <p>This implementation can work both in web and non-web contexts,
 * gracefully handling cases where HTTP request context is not available.
 * 
 */
public class SpringContextExtractor implements ContextExtractor {
    
    private static final Logger logger = LoggerFactory.getLogger(SpringContextExtractor.class);
    
    private final Guard4jProperties.Context config;
    private final UserIdSource userIdSource;
    
    // Common MDC/header keys for the trace ID (span IDs are not trace IDs)
    private static final String[] TRACE_ID_KEYS = {
        "traceId", "trace_id", "X-Trace-Id", "traceid"
    };
    private static final String[] TRACE_ID_HEADERS = headers(TRACE_ID_KEYS);

    // W3C Trace Context: version-traceid-parentid-flags, trace ID 32 lowercase hex, not all zeros
    private static final Pattern TRACEPARENT =
        Pattern.compile("^[0-9a-f]{2}-([0-9a-f]{32})-[0-9a-f]{16}-[0-9a-f]{2}(-.*)?$");
    private static final String INVALID_TRACE_ID = "0".repeat(32);
    
    // Common header/MDC keys for correlation
    private static final String[] CORRELATION_ID_KEYS = {
        "correlationId", "correlation_id", "X-Correlation-ID", "X-Correlation-Id",
        "requestId", "request_id", "X-Request-ID", "X-Request-Id"
    };
    private static final String[] CORRELATION_ID_HEADERS = headers(CORRELATION_ID_KEYS);
    
    // MDC keys for user identification, set by the application
    private static final String[] USER_ID_KEYS = {
        "userId", "user_id", "username"
    };
    
    /**
     * @param userIdSource tried first for the user ID, e.g. {@link SecurityContextUserIdSource}
     */
    public SpringContextExtractor(Guard4jProperties.Context config, UserIdSource userIdSource) {
        this.config = config;
        this.userIdSource = userIdSource;
    }

    @Override
    public Map<String, String> extractContext() {
        var request = CurrentRequest.get();
        Map<String, String> context = new HashMap<>();
        extractTraceId(request).ifPresent(value -> context.put("traceId", value));
        extractUserId().ifPresent(value -> context.put("userId", value));
        extractCorrelationId(request).ifPresent(value -> context.put("correlationId", value));
        for (var field : config.customFields()) {
            extractCustomField(field, request).ifPresent(value -> context.put(field.name(), value));
        }
        return context;
    }

    /** The {@code userId} alone, as {@link #extractContext} gives it: a custom field of that name wins. */
    Optional<String> userId() {
        if (config.customFields().isEmpty()) {
            return extractUserId();
        }
        var request = CurrentRequest.get();
        return config.customFields().stream()
            .filter(field -> "userId".equals(field.name()))
            .map(field -> extractCustomField(field, request))
            .flatMap(Optional::stream)
            .reduce((earlier, later) -> later)
            .or(this::extractUserId);
    }

    Optional<String> extractTraceId(CurrentRequest request) {
        return first(TRACE_ID_KEYS, MDC::get)
            .or(() -> first(TRACE_ID_HEADERS, request::header))
            .or(() -> traceIdFromTraceparent(request.header("traceparent")));
    }

    Optional<String> extractUserId() {
        try {
            var user = userIdSource.currentUserId();
            if (user.isPresent()) {
                return user;
            }
        } catch (RuntimeException e) {
            logger.debug("Could not extract user ID from {}: {}", userIdSource.getClass().getSimpleName(), e.getMessage());
        }
        return first(USER_ID_KEYS, MDC::get);   // never a header: the client could claim anyone
    }

    Optional<String> extractCorrelationId(CurrentRequest request) {
        return first(CORRELATION_ID_KEYS, MDC::get)
            .or(() -> first(CORRELATION_ID_HEADERS, request::header));
    }

    private Optional<String> extractCustomField(Guard4jProperties.CustomField field, CurrentRequest request) {
        var value = switch (field.source()) {
            case MDC -> MDC.get(field.key());
            case HEADER -> request.header(field.key());
            case ATTRIBUTE -> Objects.toString(request.attribute(field.key()), null);
        };
        return nonBlank(value);
    }

    /** The keys to ask a request for: unlike MDC keys, header names do not differ by case. */
    private static String[] headers(String[] keys) {
        var names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        return Arrays.stream(keys).filter(names::add).toArray(String[]::new);
    }

    /** The first of the keys for which the source has a value. */
    private static Optional<String> first(String[] keys, Function<String, String> source) {
        for (var key : keys) {
            var value = nonBlank(source.apply(key));
            if (value.isPresent()) {
                return value;
            }
        }
        return Optional.empty();
    }

    private static Optional<String> nonBlank(String value) {
        return value != null && !value.isBlank() ? Optional.of(value) : Optional.empty();
    }

    /** The trace ID of a W3C {@code traceparent} header, if it is valid. */
    private static Optional<String> traceIdFromTraceparent(String header) {
        if (header == null) {
            return Optional.empty();
        }
        var matcher = TRACEPARENT.matcher(header.trim());
        if (!matcher.matches() || matcher.group(1).equals(INVALID_TRACE_ID)) {
            return Optional.empty();
        }
        return Optional.of(matcher.group(1));
    }
}
