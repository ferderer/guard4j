package dev.guard4j;

import java.time.Instant;

/**
 * Base interface for all events that generate observability data.
 *
 * <p>ObservableEvent provides a simplified contract for events in the Emitter pattern.
 * The event class determines its type, while the logging level is determined by 
 * the emitter method used (trace, debug, info, warn, error).
 *
 * <p>Context information (user ID, request details, etc.) is handled by
 * the {@link dev.guard4j.observability.ObservabilityProcessor} implementations,
 * not by the events themselves.
 */
public interface ObservableEvent {

    /**
     * By how much this event increases its counter: 1 by default, N for an event that stands for a
     * batch of N, for example one event for N discarded items:
     *
     * <pre>{@code
     * record ItemsDiscarded(int items) implements ObservableEvent {
     *     public int metric() { return items; }
     * }
     * }</pre>
     *
     * <p>A value {@code <= 0} switches the meters of the event off. Amounts and durations are not
     * counts: they belong on {@link Measured} record components (ADR-016).
     *
     * @return the increment of the counter
     */
    default int metric() {
        return 1;
    }

    /**
     * Returns when this event occurred.
     *
     * <p>Default implementation returns the current time.
     *
     * @return the event timestamp, never null
     */
    default Instant timestamp() {
        return Instant.now();
    }
}
