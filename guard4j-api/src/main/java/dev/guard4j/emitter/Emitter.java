package dev.guard4j.emitter;

import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;
import dev.guard4j.observability.ObservabilityProcessor;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Class-specific emitter for business events.
 *
 * <p>This class follows SLF4J conventions, providing level-specific methods
 * for emitting observability events. Each method accepts an {@link ObservableEvent}
 * and processes it at the appropriate logging level.
 *
 * <p>Usage example:
 * <pre>{@code
 * public class PaymentService {
 *     private static final Emitter events = Emitter.of(PaymentService.class);
 *
 *     public void processPayment(Payment payment) {
 *         events.info(new PaymentProcessedEvent(payment.getId(), payment.getAmount()));
 *     }
 * }
 * }</pre>
 */
public final class Emitter {
    private record Registration(ObservabilityProcessor processor) {}
    private static final Registration NONE = new Registration((event, level, name) -> {});
    private static final AtomicReference<Registration> ACTIVE = new AtomicReference<>(NONE);
    private static final ClassValue<Emitter> EMITTERS = new ClassValue<>() {
        @Override
        protected Emitter computeValue(Class<?> type) {
            return new Emitter(type);
        }
    };

    private final String loggerName;

    private Emitter(Class<?> type) {
        loggerName = type.getName();
    }

    /**
     * The emitter of a class; events are logged to the logger of that class. Without a registered
     * processor, events are dropped.
     */
    public static Emitter of(Class<?> type) {
        return EMITTERS.get(type);
    }

    /**
     * Registers the adapter for this class loader.
     * @return a token that clears only this registration, never restoring its predecessor
     */
    public static AutoCloseable register(ObservabilityProcessor processor) {
        var owner = new Registration(Objects.requireNonNull(processor));
        ACTIVE.set(owner);
        return () -> ACTIVE.compareAndSet(owner, NONE);
    }

    private void emit(ObservableEvent event, Severity level) {
        ACTIVE.get().processor().process(Objects.requireNonNull(event), level, loggerName);
    }

    /**
     * Emit an event at TRACE level.
     *
     * @param event the event to emit, must not be null
     */
    public void trace(ObservableEvent event) {
        emit(event, Severity.TRACE);
    }

    /**
     * Emit an event at DEBUG level.
     *
     * @param event the event to emit, must not be null
     */
    public void debug(ObservableEvent event) {
        emit(event, Severity.DEBUG);
    }

    /**
     * Emit an event at INFO level.
     *
     * @param event the event to emit, must not be null
     */
    public void info(ObservableEvent event) {
        emit(event, Severity.INFO);
    }

    /**
     * Emit an event at WARN level.
     *
     * @param event the event to emit, must not be null
     */
    public void warn(ObservableEvent event) {
        emit(event, Severity.WARN);
    }

    /**
     * Emit an event at ERROR level.
     *
     * @param event the event to emit, must not be null
     */
    public void error(ObservableEvent event) {
        emit(event, Severity.ERROR);
    }
}
