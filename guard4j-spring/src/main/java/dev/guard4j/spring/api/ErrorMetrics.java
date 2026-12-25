package dev.guard4j.spring.api;

import dev.guard4j.error.WebError;

/**
 * Records metrics for a Guard4j {@link dev.guard4j.Guard4jError}.
 *
 * <p>The default bean exists if there is a {@code MeterRegistry} and Guard4j handles the errors of a web application;
 * without any bean the error path uses {@link #NONE}.
 * A bean of the application replaces the default and is always called, with or without a {@code MeterRegistry}.
 */
@FunctionalInterface
public interface ErrorMetrics {

    /** No metrics: errors are only logged. */
    ErrorMetrics NONE = error -> {};

    /**
     * Record a metric for the given error.
     *
     * @param error the resolved error
     */
    void record(WebError error);
}
