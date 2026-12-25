package dev.guard4j.observability;

import java.util.Map;

/**
 * Supplies the context of the current execution (trace, user, correlation ID, …) that an adapter
 * puts into the MDC. The API defines the SPI, the adapters supply the context (ADR-015). Implementations must be cheap and must not throw if there is no context.
 */
@FunctionalInterface
public interface ContextExtractor {

    /**
     * @return context key-value pairs, never null but possibly empty
     */
    Map<String, String> extractContext();
}
