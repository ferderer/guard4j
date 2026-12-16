package dev.guard4j.spring.api;

import dev.guard4j.error.WebError;

/**
 * Records metrics for a Guard4j {@link dev.guard4j.Guard4jError}.
 *
 * <p>Implement and register as a Spring Bean to customize metrics recording.
 * The default implementation uses Micrometer.
 */
public interface ErrorMetrics {

    /**
     * Record a metric for the given error.
     *
     * @param error the resolved error
     */
    void record(WebError error);
}
