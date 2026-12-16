package dev.guard4j.error;

import dev.guard4j.Guard4jError;

/**
 * Error with HTTP status mapping for web applications.
 *
 * <p>Extends the core {@link Guard4jError} with an HTTP status code.
 * Non-web applications (CLI, batch, messaging) use {@link Guard4jError} directly.
 *
 * <pre>{@code
 * public enum ApiErrors implements WebError, Categorizable, Severable {
 *     COURSE_NOT_FOUND(HttpStatus.NOT_FOUND, "Course not found",
 *                      Severity.INFO, Category.BUSINESS);
 *     // ...
 * }
 * }</pre>
 */
public interface WebError extends Guard4jError {

    /**
     * HTTP status code for this error.
     *
     * @return the HTTP status
     */
    HttpStatus httpStatus();
}
