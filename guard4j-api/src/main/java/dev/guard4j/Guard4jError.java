package dev.guard4j;

import java.util.Locale;
import java.io.Serializable;

/**
 * Core interface for all error codes in Guard4j.
 *
 * <p>Minimal contract: every error has an identity and a message.
 * Additional dimensions (severity, category, HTTP mapping) are provided
 * by separate interfaces following Interface Segregation Principle:
 * <ul>
 *   <li>{@link dev.guard4j.error.Categorizable} — error classification and retry logic</li>
 *   <li>{@link dev.guard4j.error.Severable} — severity for logging and alerting</li>
 *   <li>{@link dev.guard4j.error.WebError} — HTTP status mapping</li>
 * </ul>
 *
 * <h2>Usage</h2>
 * <pre>{@code
 * // Non-web error (CLI, batch, messaging)
 * public enum ProcessingErrors implements Guard4jError, Categorizable {
 *     IMPORT_FAILED("CSV import failed", Category.SYSTEM);
 *     // ...
 * }
 *
 * // Web error — see WebError
 * }</pre>
 */
public interface Guard4jError extends Serializable {

    /**
     * Unique identifier for this error code.
     * For enums, this returns {@link Enum#name()}.
     *
     * @return the unique error code identifier
     */
    String name();

    /**
     * Human-readable error message.
     *
     * @return the error message
     */
    String message();

    /**
     * Client-friendly error code (kebab-case).
     * Converts enum names like DAILY_LIMIT_EXCEEDED to daily-limit-exceeded.
     *
     * @return the client-friendly error code
     */
    default String code() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
