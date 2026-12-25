package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.api.ErrorResolver;
import dev.guard4j.spring.api.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * {@link Guard4jExceptionHandler} plus every other exception, mapped by the {@link ErrorResolver}.
 * Registered when {@code guard4j.web.handle-spring-exceptions} is true (default).
 */
@RestControllerAdvice
public class Guard4jCatchAllExceptionHandler extends Guard4jExceptionHandler {

    public Guard4jCatchAllExceptionHandler(Guard4jErrorHandling handling, int order) {
        super(handling, order);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handle(Exception ex, HttpServletRequest req) {
        return handling.processException(ex, req);
    }
}
