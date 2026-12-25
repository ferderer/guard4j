package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.api.ErrorResolver;
import dev.guard4j.spring.api.ErrorResponse;
import dev.guard4j.error.Guard4jException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 422 for {@code @Validated} method parameters, 500 for any other violation; the {@link ErrorResolver}
 * decides. A separate advice because Bean Validation is optional: it is only registered with
 * {@code jakarta.validation} on the classpath, so the other handlers can be loaded without it.
 *
 * <p>Ordered one step before {@link Guard4jExceptionHandler}, so that the catch-all handler does
 * not take the exception first.
 */
@RestControllerAdvice
public class Guard4jConstraintViolationHandler implements Ordered {

    private final Guard4jErrorHandling handling;
    private final int order;

    public Guard4jConstraintViolationHandler(Guard4jErrorHandling handling, int handlerOrder) {
        this.handling = handling;
        this.order = handlerOrder == Integer.MIN_VALUE ? handlerOrder : handlerOrder - 1;
    }

    @Override
    public int getOrder() {
        return order;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handle(ConstraintViolationException ex, Exception thrown, HttpServletRequest req) {
        if (thrown instanceof Guard4jException) {
            return handling.processException(thrown, req);   // the application has named the error
        }
        if (ex.getConstraintViolations() != null && !ex.getConstraintViolations().isEmpty()) {
            req.setAttribute(LevelCategoryErrorLogger.VIOLATION_PATHS,
                ex.getConstraintViolations().stream().map(violation -> violation.getPropertyPath().toString()).toList());
        }
        try {
            return handling.process(handling.resolve(ex), ex, req, Map.of(), ConstraintViolations.inputFields(ex));
        } finally {
            req.removeAttribute(LevelCategoryErrorLogger.VIOLATION_PATHS);
        }
    }
}
