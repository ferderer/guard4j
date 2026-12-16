package dev.guard4j.spring.api;

import dev.guard4j.error.WebError;

/**
 * Resolves an exception to a {@link WebError}.
 *
 * <p>Implement and register as a Spring Bean to override the default
 * Spring exception mapping behaviour.
 */
public interface ErrorResolver {

    /**
     * Resolve the given exception to a {@link WebError}.
     *
     * @param ex the exception to resolve
     * @return the resolved error, never null
     */
    WebError resolve(Throwable ex);
}
