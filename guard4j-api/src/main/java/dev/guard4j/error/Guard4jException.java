package dev.guard4j.error;

import dev.guard4j.Guard4jError;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Main exception class for Guard4j error handling.
 *
 * <p>Wraps an {@link Guard4jError} with a fluent API for contextual data.
 * Framework-specific exception handlers convert this to appropriate responses.
 *
 * <pre>{@code
 * // Simple error
 * throw new Guard4jException(OrderErrors.ORDER_NOT_FOUND);
 *
 * // With contextual data
 * throw new Guard4jException(OrderErrors.INSUFFICIENT_FUNDS)
 *     .with("accountId", "ACC-123")
 *     .with("requested", 1000.00)
 *     .with("available", 250.00);
 *
 * // Wrapping a cause
 * throw new Guard4jException(SystemErrors.DATABASE_ERROR, ex)
 *     .with("query", "findBySlug");
 * }</pre>
 */
public class Guard4jException extends RuntimeException {

    private final Guard4jError error;
    private final Map<String, Object> data = new HashMap<>();

    /**
     * Create exception with the specified error code.
     *
     * @param error the error code
     * @throws NullPointerException if error is null
     */
    public Guard4jException(Guard4jError error) {
        super(Objects.requireNonNull(error, "error must not be null").message());
        this.error = error;
    }

    /**
     * Create exception with the specified error code and cause.
     *
     * @param error the error code
     * @param cause the underlying cause
     * @throws NullPointerException if error is null
     */
    public Guard4jException(Guard4jError error, Throwable cause) {
        super(Objects.requireNonNull(error, "error must not be null").message(), cause);
        this.error = error;
    }

    /**
     * The error code.
     */
    public Guard4jError error() {
        return error;
    }

    /**
     * Contextual data attached to this exception.
     */
    public Map<String, Object> data() {
        return data;
    }

    /**
     * Add contextual data. Fluent API.
     *
     * @param key the data key
     * @param value the data value (null allowed)
     * @return this exception for chaining
     * @throws NullPointerException if key is null
     */
    public Guard4jException with(String key, Object value) {
        Objects.requireNonNull(key, "data key must not be null");
        data.put(key, value);
        return this;
    }

    @Override
    public String toString() {
        return "Guard4jException{" +
                "error=" + error.name() +
                ", message='" + getMessage() + '\'' +
                (data.isEmpty() ? "" : ", data=" + data) +
                '}';
    }
}
