package dev.guard4j.error;

import dev.guard4j.Guard4jError;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The exception for every Guard4j error. Besides the error it carries context on two separate
 * channels (ADR-020):
 *
 * <ul>
 *   <li>{@code expose} goes to the client. It takes only types that cannot carry an object graph by
 *       accident: strings, numbers, booleans, enums, records and collections of these.</li>
 *   <li>{@code log} goes only into the error's log line.</li>
 * </ul>
 *
 * <p>{@code field} adds a validation error, as for {@code @Valid}.
 *
 * <p>An application defines one subclass, such as {@code AppException}, with exactly four
 * constructors: the interface that bundles the dimensions of its errors and {@link dev.guard4j.CoreError},
 * each with and without a cause (ADR-004). It throws only this subclass. The channels are final and stay
 * the same. Further subclasses exist only where code catches them by type.
 *
 * <pre>{@code
 * public interface ShopError extends WebError, Categorizable, Severable {}
 *
 * public class AppException extends Guard4jException {
 *     public AppException(ShopError error) { super(error); }
 *     public AppException(ShopError error, Throwable cause) { super(error, cause); }
 *     public AppException(CoreError error) { super(error); }
 *     public AppException(CoreError error, Throwable cause) { super(error, cause); }
 * }
 *
 * throw new AppException(OrderError.ORDER_NOT_FOUND)
 *     .expose("orderId", orderId);
 *
 * throw new AppException(CoreError.EXTERNAL_SERVICE_ERROR, ex)
 *     .log("upstreamStatus", response.statusCode());
 *
 * throw new AppException(CoreError.VALIDATION_FAILED)
 *     .field("NotBlank", "email");
 * }</pre>
 */
public class Guard4jException extends RuntimeException {

    private final Guard4jError error;
    private final Map<String, Object> exposed = new LinkedHashMap<>();
    private final Map<String, Object> logContext = new LinkedHashMap<>();
    private final List<FieldError> fields = new ArrayList<>();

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
     * Create exception with the specified error code and cause. The cause reaches the log, with its
     * message and stack trace, but never the client.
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
    public final Guard4jError error() {
        return error;
    }

    /**
     * Sends a value to the client.
     *
     * @param key the key in the response's {@code data}
     * @param value the value, null allowed
     * @return this exception
     * @throws NullPointerException if key is null
     */
    public final Guard4jException expose(String key, String value) {
        return put(exposed, key, value);
    }

    /** Sends a value to the client, see {@link #expose(String, String)}. */
    public final Guard4jException expose(String key, Number value) {
        return put(exposed, key, value);
    }

    /** Sends a value to the client, see {@link #expose(String, String)}. */
    public final Guard4jException expose(String key, Boolean value) {
        return put(exposed, key, value);
    }

    /** Sends a value to the client, see {@link #expose(String, String)}. */
    public final Guard4jException expose(String key, Enum<?> value) {
        return put(exposed, key, value);
    }

    /**
     * Sends a record to the client, with all its components. What the record contains is not checked.
     *
     * @see #expose(String, String)
     */
    public final Guard4jException expose(String key, Record value) {
        return put(exposed, key, value);
    }

    /**
     * Sends a collection to the client, as a copy taken now.
     *
     * @param key the key in the response's {@code data}
     * @param values the elements, null allowed
     * @return this exception
     * @throws NullPointerException if key is null
     * @throws IllegalArgumentException if an element is neither a {@code String}, {@code Number},
     *         {@code Boolean}, {@code Enum} or {@code Record} nor null
     */
    public final Guard4jException expose(String key, Collection<?> values) {
        Objects.requireNonNull(key, "key must not be null");
        if (values == null) {
            return put(exposed, key, null);
        }
        for (var value : values) {
            if (!(value == null || value instanceof String || value instanceof Number || value instanceof Boolean
                    || value instanceof Enum<?> || value instanceof Record)) {
                throw new IllegalArgumentException("expose(\"" + key + "\"): " + value.getClass().getName()
                    + " is not allowed; elements must be String, Number, Boolean, Enum or Record");
            }
        }
        return put(exposed, key, Collections.unmodifiableList(new ArrayList<>(values)));
    }

    /**
     * Adds a value to the error's log line. It is never sent to the client.
     *
     * @param key the key in the log line
     * @param value the value, null allowed
     * @return this exception
     * @throws NullPointerException if key is null
     */
    public final Guard4jException log(String key, Object value) {
        return put(logContext, key, value);
    }

    /**
     * Adds a validation error to the response's {@code fields}.
     *
     * @param code the simple name of the constraint, e.g. {@code NotBlank}
     * @param path the field or parameter; empty for a constraint on the whole object
     * @return this exception
     * @throws NullPointerException if code or path is null
     */
    public final Guard4jException field(String code, String path) {
        fields.add(new FieldError(
            Objects.requireNonNull(code, "code must not be null"),
            Objects.requireNonNull(path, "path must not be null")));
        return this;
    }

    /** What goes to the client, in the order of the calls. Unmodifiable. */
    public final Map<String, Object> exposed() {
        return Collections.unmodifiableMap(exposed);
    }

    /** What goes into the log line only, in the order of the calls. Unmodifiable. */
    public final Map<String, Object> logContext() {
        return Collections.unmodifiableMap(logContext);
    }

    /** The validation errors, in the order of the calls. Unmodifiable. */
    public final List<FieldError> fields() {
        return Collections.unmodifiableList(fields);
    }

    private Guard4jException put(Map<String, Object> target, String key, Object value) {
        target.put(Objects.requireNonNull(key, "key must not be null"), value);
        return this;
    }

    /**
     * Class, error name and message only. Whatever prints the exception, also outside Guard4j, prints
     * this; the context belongs to the error's log line alone.
     */
    @Override
    public final String toString() {
        return getClass().getSimpleName() + "{error=" + error.name() + ", message='" + getMessage() + "'}";
    }
}
