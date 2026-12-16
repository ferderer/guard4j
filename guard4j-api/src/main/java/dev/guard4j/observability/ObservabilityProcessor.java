package dev.guard4j.observability;

import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;

/**
 * Receives every emitted event. An adapter registers one with
 * {@link dev.guard4j.emitter.Emitter#register}; it is called on the emitting thread.
 */
@FunctionalInterface
public interface ObservabilityProcessor {

    /**
     * @param event      the event
     * @param severity   the level of the emitter method that was called
     * @param loggerName the name of the emitting class
     */
    void processWithSeverity(ObservableEvent event, Severity severity, String loggerName);
}
