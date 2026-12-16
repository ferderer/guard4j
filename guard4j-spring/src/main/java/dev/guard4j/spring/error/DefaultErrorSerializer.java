package dev.guard4j.spring.error;

import dev.guard4j.spring.api.ErrorSerializer;
import dev.guard4j.error.WebError;

import java.util.List;
import java.util.Map;

/**
 * Default {@link ErrorSerializer} that produces a standard {@link ErrorResponse}.
 */
public class DefaultErrorSerializer implements ErrorSerializer {

    @Override
    public ErrorResponse serialize(WebError error, Map<String, Object> data) {
        return ErrorResponse.of(error, data);
    }

    @Override
    public ErrorResponse serializeValidation(WebError error, List<ErrorResponse.FieldError> fields) {
        return ErrorResponse.ofValidation(error, fields);
    }
}
