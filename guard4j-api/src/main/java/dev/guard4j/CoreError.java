package dev.guard4j;

import dev.guard4j.error.Categorizable;
import dev.guard4j.error.Category;
import dev.guard4j.error.Severable;
import dev.guard4j.error.Severity;
import dev.guard4j.error.HttpStatus;
import dev.guard4j.error.WebError;

/**
 * Standard error codes provided by Guard4j.
 *
 * <p>These error codes cover common web application scenarios.
 * Applications can use these directly or create their own domain-specific
 * error codes by implementing {@link Guard4jError} (or {@link WebError}) with
 * the desired classification interfaces.
 */
public enum CoreError implements WebError, Categorizable, Severable {

    // Validation Errors (400 Bad Request; 422 for a failed validation)
    VALIDATION_FAILED(HttpStatus.UNPROCESSABLE_ENTITY, "Validation failed", Severity.WARN, Category.VALIDATION),
    REQUIRED_FIELD_MISSING(HttpStatus.BAD_REQUEST, "Required field is missing", Severity.WARN, Category.VALIDATION),
    INVALID_FORMAT(HttpStatus.BAD_REQUEST, "Invalid format", Severity.WARN, Category.VALIDATION),
    INVALID_VALUE(HttpStatus.BAD_REQUEST, "Invalid value", Severity.WARN, Category.VALIDATION),

    // Authentication & Authorization (401/403)
    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "Authentication required", Severity.WARN, Category.SECURITY),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid credentials", Severity.WARN, Category.SECURITY),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Authentication token has expired", Severity.INFO, Category.SECURITY),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "Access denied", Severity.WARN, Category.SECURITY),
    INSUFFICIENT_PERMISSIONS(HttpStatus.FORBIDDEN, "Insufficient permissions", Severity.WARN, Category.SECURITY),

    // Resource Management (404/409/410)
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found", Severity.INFO, Category.BUSINESS),
    RESOURCE_ALREADY_EXISTS(HttpStatus.CONFLICT, "Resource already exists", Severity.WARN, Category.BUSINESS),
    RESOURCE_CONFLICT(HttpStatus.CONFLICT, "Resource conflict", Severity.WARN, Category.BUSINESS),
    RESOURCE_GONE(HttpStatus.GONE, "Resource no longer available", Severity.INFO, Category.BUSINESS),

    // Business Logic Errors (422)
    BUSINESS_RULE_VIOLATION(HttpStatus.UNPROCESSABLE_ENTITY, "Business rule violation", Severity.WARN, Category.BUSINESS),
    OPERATION_NOT_ALLOWED(HttpStatus.UNPROCESSABLE_ENTITY, "Operation not allowed", Severity.WARN, Category.BUSINESS),

    // Rate Limiting (429)
    RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded", Severity.WARN, Category.SYSTEM),
    QUOTA_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "Quota exceeded", Severity.WARN, Category.BUSINESS),

    // System Errors (500)
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", Severity.ERROR, Category.INTERNAL),
    DATABASE_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Database error", Severity.ERROR, Category.SYSTEM),
    DATABASE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Database unavailable", Severity.ERROR, Category.SYSTEM),
    CONFIGURATION_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Configuration error", Severity.ERROR, Category.INTERNAL),

    // External Service Errors (502/503/504)
    EXTERNAL_SERVICE_ERROR(HttpStatus.BAD_GATEWAY, "External service error", Severity.ERROR, Category.EXTERNAL),
    EXTERNAL_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "External service unavailable", Severity.WARN, Category.EXTERNAL),
    EXTERNAL_SERVICE_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "External service timeout", Severity.WARN, Category.EXTERNAL);

    private final HttpStatus httpStatus;
    private final String message;
    private final Severity severity;
    private final Category category;

    CoreError(HttpStatus httpStatus, String message, Severity severity, Category category) {
        this.httpStatus = httpStatus;
        this.message = message;
        this.severity = severity;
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
        return severity;
    }

    @Override
    public Category category() {
        return category;
    }
}
