package dev.guard4j.error;

/**
 * Severity dimension for logging and alerting.
 *
 * <p>Orthogonal to {@link dev.guard4j.Guard4jError} — implement alongside it on error enums
 * that need severity-based log routing or alert escalation.
 */
public interface Severable {

    /**
     * Severity level for logging and monitoring.
     *
     * @return the severity level
     */
    Severity severity();
}
