package dev.guard4j.spring.api;

import dev.guard4j.error.FieldError;

import java.util.List;
import java.util.Map;

/**
 * The body of every error response (ADR-008). Guard4j creates it; an application only renders it, for
 * example with a message converter that writes it as HTML.
 *
 * <p>{@code error} is always a JSON object with the dimensions a client acts on,
 * including those the application adds; {@code severity} and the HTTP status are not among them. The request path stays internal.
 *
 * <p>Example JSON (standard):
 * <pre>{@code
 * {
 *   "timestamp": 1234567890123,
 *   "status": 404,
 *   "error": {
 *     "name": "RESOURCE_NOT_FOUND",
 *     "code": "resource-not-found",
 *     "message": "Resource not found",
 *     "category": "BUSINESS",
 *     "retryable": false
 *   },
 *   "data": { "resource": "order", "id": "123" },
 *   "fields": []
 * }
 * }</pre>
 *
 * <p>Example JSON (validation):
 * <pre>{@code
 * {
 *   "timestamp": 1234567890123,
 *   "status": 422,
 *   "error": { "name": "VALIDATION_FAILED", ... },
 *   "data": {},
 *   "fields": [
 *     { "code": "NotBlank", "path": "email" }
 *   ]
 * }
 * }</pre>
 *
 * @param timestamp milliseconds since the epoch; a number whatever the application configures for dates
 * @param status    the HTTP status
 * @param error     the error's dimensions
 * @param data      what the exception exposes; empty, never null
 * @param fields    the validation errors; empty, never null
 */
public record ErrorResponse(
    long timestamp,
    int status,
    Map<String, Object> error,
    Map<String, Object> data,
    List<FieldError> fields
) {}
