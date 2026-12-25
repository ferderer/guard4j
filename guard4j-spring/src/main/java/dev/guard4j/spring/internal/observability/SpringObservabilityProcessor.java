package dev.guard4j.spring.internal.observability;

import dev.guard4j.spring.api.EventMetrics;
import dev.guard4j.error.Severity;
import dev.guard4j.observability.ContextExtractor;
import dev.guard4j.observability.ObservabilityProcessor;
import dev.guard4j.ObservableEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The starter's {@link ObservabilityProcessor}: records an event through {@link EventMetrics} and
 * writes a structured log line to the logger of the emitting class. It does not reference
 * Micrometer, so events are logged without it. The log line and the MDC keys are described at
 * <a href="https://guard4j.dev/observability">guard4j.dev/observability</a>.
 */
public class SpringObservabilityProcessor implements ObservabilityProcessor {

    private static final ClassValue<String> EVENT_TYPES = new ClassValue<>() {
        @Override
        protected String computeValue(Class<?> type) {
            return type.getSimpleName()
                .replaceAll("([a-z0-9])([A-Z])", "$1-$2")
                .toLowerCase(Locale.ROOT);
        }
    };

    /** The class name in kebab-case. */
    static String eventType(ObservableEvent event) {
        return EVENT_TYPES.get(event.getClass());
    }

    private static final Logger log = LoggerFactory.getLogger(SpringObservabilityProcessor.class);

    private final EventMetrics metrics;
    private final ContextExtractor contextExtractor;

    public SpringObservabilityProcessor(EventMetrics metrics, ContextExtractor contextExtractor) {
        this.metrics = metrics;
        this.contextExtractor = contextExtractor;
    }

    @Override
    public void process(ObservableEvent event, Severity level, String loggerName) {
        // Never let observability processing break the main application flow, and never let a
        // failure in metrics prevent the log line (ADR-016).
        try {
            metrics.record(event, level);
        } catch (Exception e) {
            log.warn("Failed to record metrics for event: {}", eventType(event), e);
        }
        try {
            processLogging(event, level, loggerName);
        } catch (Exception e) {
            log.warn("Failed to log event: {}", eventType(event), e);
        }
    }

    /**
     * Process structured logging for the given event with the specified level and logger.
     *
     * <p>The MDC entries are set only around the log call. Values that were in the MDC before are
     * restored afterwards. The context is extracted only if the MDC does not hold it already.
     */
    private void processLogging(ObservableEvent event, Severity level, String loggerName) {
        var logger = LoggerFactory.getLogger(loggerName);
        if (!logger.isEnabledForLevel(slf4jLevel(level))) {
            return;   // no fields, MDC or context extraction for a line nobody writes
        }
        var fields = EventFields.of(event);
        var entries = new LinkedHashMap<String, String>();
        entries.put("guard4j.event.type", eventType(event));
        fields.forEach((name, value) -> entries.put("guard4j.event.data." + name, value == null ? null : String.valueOf(value)));
        if (!CurrentRequest.contextIsInMdc()) {
            try {
                // Async and scheduled work, and security filters that run before the user is in the MDC.
                contextExtractor.extractContext().forEach((key, value) -> {
                    if (MDC.get(key) == null) {
                        entries.put(key, value);
                    }
                });
            } catch (Exception e) {
                log.debug("Failed to extract context: {}", e.getMessage());
            }
        }

        var previous = new HashMap<String, String>();
        entries.forEach((key, value) -> {
            if (value != null) {
                previous.put(key, MDC.get(key));
                MDC.put(key, value);
            }
        });
        try {
            logEvent(logger, event, fields, level);
        } finally {
            previous.forEach((key, value) -> {
                if (value == null) {
                    MDC.remove(key);
                } else {
                    MDC.put(key, value);
                }
            });
        }
    }

    /**
     * Log the event with its fields, e.g. {@code Guard4j event: payment-processed {paymentId=P-1, amount=12.50}}.
     * The level is the log level.
     */
    private static void logEvent(Logger logger, ObservableEvent event, Map<String, Object> fields, Severity level) {
        String message = fields.isEmpty() ? "Guard4j event: {}" : "Guard4j event: {} {}";
        Object[] args = fields.isEmpty() ? new Object[] {eventType(event)} : new Object[] {eventType(event), fields};

        switch (level) {
            case TRACE -> logger.trace(message, args);
            case DEBUG -> logger.debug(message, args);
            case INFO -> logger.info(message, args);
            case WARN -> logger.warn(message, args);
            case ERROR, FATAL -> logger.error(message, args);
        }
    }

    private static Level slf4jLevel(Severity severity) {
        return switch (severity) {
            case TRACE -> Level.TRACE;
            case DEBUG -> Level.DEBUG;
            case INFO -> Level.INFO;
            case WARN -> Level.WARN;
            case ERROR, FATAL -> Level.ERROR;
        };
    }
}
