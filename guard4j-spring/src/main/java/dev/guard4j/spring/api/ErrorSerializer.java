package dev.guard4j.spring.api;

import dev.guard4j.spring.error.ErrorResponse;
import dev.guard4j.error.WebError;

import java.util.Map;

/**
 * Serializes a Guard4j {@link dev.guard4j.Guard4jError} into an {@link ErrorResponse}.
 *
 * <p>Implement and register as a Spring Bean to customize the error
 * response structure.
 */
public interface ErrorSerializer {

    /**
     * Serialize an error into an {@link ErrorResponse}.
     *
     * @param error the error to serialize
     * @param data  additional context data, may be empty
     * @return the serialized error response, never null
     */
    ErrorResponse serialize(WebError error, Map<String, Object> data);

    /**
     * Serialize a validation error into an {@link ErrorResponse}.
     *
     * @param error  the validation error; its HTTP status is the response status
     * @param fields the list of field errors
     * @return the serialized error response, never null
     */
    ErrorResponse serializeValidation(WebError error, java.util.List<ErrorResponse.FieldError> fields);
}
