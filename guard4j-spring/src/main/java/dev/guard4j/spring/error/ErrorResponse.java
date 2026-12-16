package dev.guard4j.spring.error;

import dev.guard4j.error.WebError;

import java.util.List;
import java.util.Map;

/**
 * Standard error response structure for Guard4j Spring Boot integration (ADR-008).
 *
 * <p>{@code error} is always a JSON object with the values of all classification
 * dimensions of the error enum, including dimensions the application adds
 * (see {@link ErrorDimensions}). The request path stays internal.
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
 *     "httpStatus": 404,
 *     "retryable": false,
 *     "severity": "INFO"
 *   },
 *   "data": { "resource": "order", "id": "123" },
 *   "fields": null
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
 */
public record ErrorResponse(
    long timestamp,
    int status,
    Map<String, Object> error,
    Map<String, Object> data,
    List<FieldError> fields          // null wenn keine Validierungsfehler
) {

    /**
     * One violated constraint. The rejected value is not sent back: it can be a password or another
     * secret, and response bodies end up in proxy logs and error trackers. The client knows what it
     * sent.
     *
     * @param code the simple name of the constraint, e.g. {@code Size}
     * @param path the field or parameter; empty for class-level constraints
     */
    public record FieldError(String code, String path) {}

    public static ErrorResponse of(WebError error, Map<String, Object> data) {
        return new ErrorResponse(
            System.currentTimeMillis(),
            error.httpStatus().value(),
            ErrorDimensions.of(error),
            data != null ? data : Map.of(),
            null
        );
    }

    public static ErrorResponse ofValidation(WebError error, List<FieldError> fields) {
        return new ErrorResponse(
            System.currentTimeMillis(),
            error.httpStatus().value(),
            ErrorDimensions.of(error),
            Map.of(),
            fields
        );
    }
}
