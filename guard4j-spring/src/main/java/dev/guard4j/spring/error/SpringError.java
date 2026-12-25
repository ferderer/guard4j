package dev.guard4j.spring.error;

import dev.guard4j.CoreError;
import dev.guard4j.error.Categorizable;
import dev.guard4j.error.Category;
import dev.guard4j.error.Severity;
import dev.guard4j.error.Severable;
import dev.guard4j.error.HttpStatus;
import dev.guard4j.error.WebError;

/**
 * The errors that exist only through Spring or the HTTP protocol, and the finer ones the starter
 * tells apart in Spring's exceptions. Where an exception means what a {@link CoreError} means, it
 * maps to that value instead (ADR-005). The mapping itself is internal; an application changes it with
 * an {@link dev.guard4j.spring.api.ErrorResolver} bean.
 */
public enum SpringError implements WebError, Categorizable, Severable {

    // === Spring Security (ADR-011) ===
    CREDENTIALS_EXPIRED(HttpStatus.UNAUTHORIZED, "Credentials have expired", Severity.INFO, Category.SECURITY),
    COMPROMISED_PASSWORD(HttpStatus.UNAUTHORIZED, "Password has been compromised", Severity.WARN, Category.SECURITY),
    CSRF_ERROR(HttpStatus.FORBIDDEN, "CSRF token invalid or missing", Severity.WARN, Category.SECURITY),
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Request rejected", Severity.INFO, Category.VALIDATION),
    PASSWORD_POLICY(HttpStatus.BAD_REQUEST, "Password does not meet policy", Severity.INFO, Category.VALIDATION),

    // === HTTP protocol ===
    // A request that cannot be read is 400; field validation is CoreError.VALIDATION_FAILED, 422 (ADR-007).
    ENDPOINT_NOT_FOUND(HttpStatus.NOT_FOUND, "Endpoint not found", Severity.INFO, Category.VALIDATION),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "HTTP method not allowed for this endpoint", Severity.WARN, Category.VALIDATION),
    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "Requested media type is not available", Severity.INFO, Category.VALIDATION),
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "Request payload is too large", Severity.INFO, Category.VALIDATION),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Content type is not supported", Severity.INFO, Category.VALIDATION),
    MESSAGE_NOT_READABLE(HttpStatus.BAD_REQUEST, "Request body cannot be read", Severity.WARN, Category.VALIDATION),
    MISSING_PARAMETER(HttpStatus.BAD_REQUEST, "Required request parameter is missing", Severity.WARN, Category.VALIDATION),
    TYPE_MISMATCH(HttpStatus.BAD_REQUEST, "Parameter type mismatch", Severity.WARN, Category.VALIDATION),
    BINDING_ERROR(HttpStatus.BAD_REQUEST, "Request binding failed", Severity.WARN, Category.VALIDATION),

    // === System ===
    NOT_IMPLEMENTED(HttpStatus.NOT_IMPLEMENTED, "Feature not implemented", Severity.WARN, Category.INTERNAL),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Service temporarily unavailable", Severity.WARN, Category.SYSTEM);

    private final HttpStatus httpStatus;
    private final String message;
    private final Severity level;
    private final Category category;

    SpringError(HttpStatus httpStatus, String message, Severity level, Category category) {
        this.httpStatus = httpStatus;
        this.message = message;
        this.level = level;
        this.category = category;
    }

    @Override
    public HttpStatus httpStatus() {
        return httpStatus;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public Severity severity() {
        return level;
    }

    @Override
    public Category category() {
        return category;
    }
}
