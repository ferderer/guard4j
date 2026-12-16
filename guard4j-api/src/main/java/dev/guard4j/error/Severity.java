package dev.guard4j.error;

/**
 * Unified level enum for errors, events, and logging.
 *
 * <p>This enum serves multiple purposes:
 * <ul>
 *   <li><strong>Error Severity</strong> - How severe an error is</li>
 *   <li><strong>Event Log Level</strong> - How to log business events</li>
 *   <li><strong>Alerting</strong> - What priority alerts should have</li>
 * </ul>
 *
 * <p>Levels are declared from least to most severe, so {@code compareTo} orders them.
 */
public enum Severity {

    /**
     * Trace level - very detailed diagnostic information.
     * Typically only enabled in development for debugging specific issues.
     * No alerting recommended.
     */
    TRACE,

    /**
     * Debug level - detailed diagnostic information.
     * Useful for debugging and detailed troubleshooting.
     * No alerting recommended.
     */
    DEBUG,

    /**
     * Info level - general information about application flow.
     * Standard level for business events and normal operations.
     * Low priority alerting if any.
     */
    INFO,

    /**
     * Warn level - potentially harmful situations.
     * Used for recoverable errors and unexpected conditions.
     * Medium priority alerting - investigate during business hours.
     */
    WARN,

    /**
     * Error level - error events that don't stop the application.
     * Used for most application errors and exceptions.
     * High priority alerting - immediate attention during business hours.
     */
    ERROR,

    /**
     * Fatal level - very severe error events that may cause the application to abort.
     * Reserved for critical system failures.
     * Critical alerting - immediate 24/7 attention required.
     */
    FATAL
}
