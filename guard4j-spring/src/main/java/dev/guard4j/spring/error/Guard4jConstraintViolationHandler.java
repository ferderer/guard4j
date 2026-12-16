package dev.guard4j.spring.error;

import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;
import dev.guard4j.spring.api.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import java.util.ArrayList;
import org.springframework.core.Ordered;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 422 for {@code @Validated} method parameters. A separate advice because Bean Validation is
 * optional: it is only registered with {@code jakarta.validation} on the classpath, so the other
 * handlers can be loaded without it.
 *
 * <p>Ordered one step before {@link Guard4jExceptionHandler}, so that the catch-all handler does
 * not take the exception first.
 */
@RestControllerAdvice
public class Guard4jConstraintViolationHandler extends Guard4jErrorHandling implements Ordered {

    private final int order;

    public Guard4jConstraintViolationHandler(ErrorResolver resolver,
                                             ErrorLogger logger,
                                             ErrorMetrics metrics,
                                             ErrorSerializer serializer,
                                             DebugInfo debugInfo,
                                             int handlerOrder) {
        super(resolver, logger, metrics, serializer, debugInfo);
        this.order = handlerOrder == Integer.MIN_VALUE ? handlerOrder : handlerOrder - 1;
    }

    @Override
    public int getOrder() {
        return order;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handle(ConstraintViolationException ex, Exception thrown, HttpServletRequest req) {
        if (thrown instanceof Guard4jException) {
            return processException(thrown, req);   // the application has named the error
        }
        var violations = ex.getConstraintViolations();
        if (violations == null || violations.isEmpty()) {
            return process(CoreError.INTERNAL_ERROR, ex, req, java.util.Map.of());
        }
        var fields = new ArrayList<ErrorResponse.FieldError>();
        var paths = new ArrayList<String>();
        for (var violation : violations) {
            var path = violation.getPropertyPath();
            paths.add(path.toString());
            boolean input = false;
            String field = "";
            for (var node : path) {
                if (node.getKind() == ElementKind.RETURN_VALUE) {
                    input = false;
                    break;
                }
                if (node.getKind() == ElementKind.PARAMETER || node.getKind() == ElementKind.CROSS_PARAMETER) {
                    input = true;
                }
                if (node.getKind() == ElementKind.PARAMETER || node.getKind() == ElementKind.PROPERTY) {
                    field = node.getName();
                }
            }
            if (input) {
                fields.add(new ErrorResponse.FieldError(
                    violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName(), field));
            }
        }
        req.setAttribute(LevelCategoryErrorLogger.VIOLATION_PATHS, paths);
        try {
            return fields.size() == violations.size()
                ? processValidation(CoreError.VALIDATION_FAILED, ex, fields, req)
                : process(CoreError.INTERNAL_ERROR, ex, req, java.util.Map.of());
        } finally {
            req.removeAttribute(LevelCategoryErrorLogger.VIOLATION_PATHS);
        }
    }
}
