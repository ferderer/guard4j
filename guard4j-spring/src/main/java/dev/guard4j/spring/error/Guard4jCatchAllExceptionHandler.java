package dev.guard4j.spring.error;

import dev.guard4j.spring.api.*;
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

    public Guard4jCatchAllExceptionHandler(ErrorResolver resolver,
                                           ErrorLogger logger,
                                           ErrorMetrics metrics,
                                           ErrorSerializer serializer,
                                           DebugInfo debugInfo,
                                           int order) {
        super(resolver, logger, metrics, serializer, debugInfo, order);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handle(Exception ex, HttpServletRequest req) {
        return processException(ex, req);
    }
}
