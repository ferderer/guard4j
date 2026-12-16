package dev.guard4j.observability;

import java.util.Map;

/**
 * Supplies the context of the current execution (trace, user, correlation ID, …) that an adapter
 * adds to event logs. Implementations must be cheap and must not throw if there is no context.
 */
@FunctionalInterface
public interface ContextExtractor {

    /**
     * @return context key-value pairs, never null but possibly empty
     */
    Map<String, String> extractContext();
}
