package dev.guard4j.spring.error;

import dev.guard4j.CoreError;
import dev.guard4j.error.WebError;
import dev.guard4j.spring.api.ErrorResolver;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Default {@link ErrorResolver}: the explicit {@link SpringError} mapping first; otherwise the
 * status Spring gives the exception ({@link ErrorResponse}, e.g. {@code ResponseStatusException}, or {@link ResponseStatus @ResponseStatus}) through
 * {@link SpringError#forStatus(Integer)}, where 404 is {@link CoreError#RESOURCE_NOT_FOUND};
 * otherwise {@link CoreError#INTERNAL_ERROR}.
 */
public class SpringErrorResolver implements ErrorResolver {

    @Override
    public WebError resolve(Throwable ex) {
        var mapped = SpringError.find(ex);
        if (mapped != null) {
            return mapped;
        }
        var status = springStatus(ex);
        if (status == null) {
            return CoreError.INTERNAL_ERROR;
        }
        // An application that answers 404 means missing data; a missing route is mapped above.
        return status == 404 ? CoreError.RESOURCE_NOT_FOUND : SpringError.forStatus(status);
    }

    private static Integer springStatus(Throwable ex) {
        if (ex instanceof ErrorResponse response) {
            return response.getStatusCode().value();
        }
        if (ex == null) {
            return null;
        }
        var annotation = AnnotatedElementUtils.findMergedAnnotation(ex.getClass(), ResponseStatus.class);
        return annotation != null ? annotation.code().value() : null;
    }
}
