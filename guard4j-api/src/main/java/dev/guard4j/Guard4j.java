package dev.guard4j;

import dev.guard4j.emitter.Emitter;

/**
 * Main entry point for Guard4j observability using the Emitter pattern.
 *
 * <p>Guard4j provides a unified API for emitting observability events
 * across different Java frameworks. This class serves as the primary interface for
 * applications to obtain emitters for event emission.
 *
 * <h2>Setup</h2>
 * <p>Framework integrations automatically configure the processor during application startup:
 * <pre>{@code
 * // Automatic setup by the Spring Boot starter
 * // No manual configuration required
 * }</pre>
 *
 * <h2>Emitting Events</h2>
 * <pre>{@code
 * public class PaymentService {
 *     private static final Emitter events = Guard4j.getEmitter(PaymentService.class);
 *
 *     public void processPayment(Payment payment) {
 *         events.info(new PaymentProcessedEvent(payment.getId(), payment.getAmount()));
 *     }
 * }
 * }</pre>
 *
 * <h2>Event Definition</h2>
 * <pre>{@code
 * public record PaymentProcessedEvent(String paymentId, BigDecimal amount)
 *     implements ObservableEvent {}
 * }</pre>
 *
 * <h2>Framework Integration</h2>
 * <p>{@code guard4j-spring-boot-starter} configures this class automatically.
 */
public final class Guard4j {

    /**
     * Private constructor to prevent instantiation.
     * This is a utility class with only static methods.
     */
    private Guard4j() {}

    /**
     * Gets an emitter for the specified class.
     *
     * <p>The emitter provides SLF4J-style logging methods (trace, debug, info, warn, error)
     * for emitting observability events. Events are processed on the calling thread.
     *
     * <p>If no processor is configured, events are silently ignored.
     *
     * @param clazz the class for which to get an emitter
     * @return an emitter instance for the specified class, never null
     */
    public static Emitter getEmitter(Class<?> clazz) {
        return Emitter.of(clazz);
    }
}
