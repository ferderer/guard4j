package dev.guard4j.spring.api;

import dev.guard4j.error.WebError;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Logs a Guard4j {@link dev.guard4j.Guard4jError}.
 *
 * <p>Implement and register as a Spring Bean to customize logging behaviour.
 * The default implementation uses {@link dev.guard4j.error.Severable#severity()} and
 * {@link dev.guard4j.error.Categorizable#category()} to determine log level and stack-trace inclusion.
 */
public interface ErrorLogger {

    /**
     * Log the given error.
     *
     * @param error   the resolved error
     * @param cause   the original exception; {@code null} if the request failed without one
     *                (the {@code /error} dispatch)
     * @param request the current HTTP request
     */
    void log(WebError error, Throwable cause, HttpServletRequest request);
}
