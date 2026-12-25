package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.error.SpringError;
import dev.guard4j.error.Categorizable;
import dev.guard4j.error.Category;
import dev.guard4j.error.HttpStatus;
import dev.guard4j.error.Severable;
import dev.guard4j.error.Severity;
import dev.guard4j.error.WebError;

/**
 * Error for an HTTP status that reaches {@code /error} without an exception and has no
 * {@link SpringError} of its own, e.g. a filter's {@code sendError(418)}. It keeps the status.
 *
 * <p>Name {@code HTTP_<status>} (so {@code guard4j.level-overrides.HTTP_418} works), message is
 * the reason phrase. 4xx is {@code VALIDATION}/{@code INFO}, 5xx is {@code INTERNAL}/{@code ERROR}
 * (the origin is unknown, so no retry is suggested; ADR-002).
 */
record HttpStatusError(int status) implements WebError, Categorizable, Severable {

    @Override
    public String name() {
        return "HTTP_" + status;
    }

    @Override
    public String message() {
        var known = org.springframework.http.HttpStatus.resolve(status);
        return known != null ? known.getReasonPhrase() : "HTTP " + status;
    }

    @Override
    public HttpStatus httpStatus() {
        return new HttpStatus(status);
    }

    @Override
    public Category category() {
        return status >= 500 ? Category.INTERNAL : Category.VALIDATION;
    }

    @Override
    public Severity severity() {
        return status >= 500 ? Severity.ERROR : Severity.INFO;
    }
}
