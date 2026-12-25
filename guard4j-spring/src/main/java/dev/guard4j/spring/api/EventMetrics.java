package dev.guard4j.spring.api;

import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;

/**
 * Metrics for emitted events. Kept apart from logging so that events are logged even
 * without Micrometer or a {@code MeterRegistry}.
 *
 * <p>The default bean exists if there is a {@code MeterRegistry}; without any bean the processor uses {@link #NONE}.
 * A bean of the application replaces the default and is always called, with or without a {@code MeterRegistry}.
 */
@FunctionalInterface
public interface EventMetrics {

    /** No metrics: events are only logged. */
    EventMetrics NONE = (event, level) -> {};

    void record(ObservableEvent event, Severity level);
}
