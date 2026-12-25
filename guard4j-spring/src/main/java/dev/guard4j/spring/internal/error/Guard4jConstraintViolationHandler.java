package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.api.ErrorResponse;
import dev.guard4j.error.Guard4jException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.core.Ordered;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * The entry point for violations of {@code @Validated} beans and of objects the application validated
 * itself; {@link Guard4jErrorHandling} does the work. A separate advice because Bean Validation is
 * optional: it is only registered with {@code jakarta.validation} on the classpath, so the other handlers
 * can be loaded without it.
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
        // Spring also comes here when the violation is only the cause; a Guard4jException has named its error.
        return handling.processException(thrown instanceof Guard4jException ? thrown : ex, req);
    }
}
