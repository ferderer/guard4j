package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.api.ErrorResponse;
import dev.guard4j.error.Guard4jException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * The entry point for exceptions of controllers; {@link Guard4jErrorHandling} does the work.
 *
 * <p>Handles {@link Guard4jException} and validation errors. {@link Guard4jCatchAllExceptionHandler}
 * adds all other exceptions; it is the default ({@code guard4j.web.handle-spring-exceptions=true}).
 * With {@code false} only this class is registered, so other exceptions reach the application's
 * own {@code @ExceptionHandler}s and Spring's resolvers first, and whatever ends on {@code /error}
 * is still rendered by {@link Guard4jErrorController}.
 *
 * <p>The order comes from {@code guard4j.web.handler-order} (default -100, i.e. before
 * application advices without {@code @Order}).
 *
 * <p>Note: does NOT catch Filter-level exceptions — those are handled by
 * {@link Guard4jErrorController} via the ErrorPage redirect mechanism.
 */
@RestControllerAdvice
public class Guard4jExceptionHandler implements Ordered {

    final Guard4jErrorHandling handling;
    private final int order;

    public Guard4jExceptionHandler(Guard4jErrorHandling handling, int order) {
        this.handling = handling;
        this.order = order;
    }

    @Override
    public int getOrder() {
        return order;
    }

    // One method per type: Spring also matches the cause, and hands over the exception of the parameter's type.

    @ExceptionHandler(Guard4jException.class)
    public ResponseEntity<ErrorResponse> handle(Guard4jException ex, HttpServletRequest req) {
        return handling.processException(ex, req);
    }

    /** {@code @Valid} on a request body. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handle(MethodArgumentNotValidException ex, HttpServletRequest req) {
        return handling.processException(ex, req);
    }

    /**
     * Constraints on controller method parameters (Spring's built-in method validation). It also replaces
     * {@link MethodArgumentNotValidException} as soon as a parameter of the method has a constraint.
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handle(HandlerMethodValidationException ex, HttpServletRequest req) {
        return handling.processException(ex, req);
    }

    // ConstraintViolationException (@Validated): Guard4jConstraintViolationHandler, only with Bean Validation
}
