package dev.guard4j.spring.observability;

import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;

/**
 * Metrics for emitted events. Kept apart from logging so that events are logged even
 * without Micrometer or a {@code MeterRegistry}.
 *
 * <p>The default with a {@code MeterRegistry} is {@link MicrometerEventMetrics}; without one
 * the processor uses {@link #NONE}.
 */
@FunctionalInterface
public interface EventMetrics {

    /** No metrics: events are only logged. */
    EventMetrics NONE = (event, level) -> {};

    void record(ObservableEvent event, Severity level);
}
