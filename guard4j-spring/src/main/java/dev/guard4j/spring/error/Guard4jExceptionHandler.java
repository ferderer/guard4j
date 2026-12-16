package dev.guard4j.spring.error;

import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;
import dev.guard4j.spring.api.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Objects;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.Ordered;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Global exception handler — pure orchestration, no business logic.
 *
 * <p>All logic is in {@link Guard4jErrorHandling}. This class only maps
 * Spring exception handler entry points to shared processing methods.
 *
 * <p>All concerns are delegated to interchangeable SPI beans:
 * <ul>
 *   <li>{@link ErrorResolver}        — Exception → Error mapping</li>
 *   <li>{@link ErrorLogger}          — Logging strategy</li>
 *   <li>{@link ErrorMetrics}         — Micrometer counter</li>
 *   <li>{@link ErrorSerializer}      — Error → ErrorResponse</li>
 * </ul>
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
public class Guard4jExceptionHandler extends Guard4jErrorHandling implements Ordered {

    /** Default of {@code guard4j.web.handler-order}. */
    public static final int DEFAULT_ORDER = -100;

    private final int order;

    public Guard4jExceptionHandler(ErrorResolver resolver,
                                   ErrorLogger logger,
                                   ErrorMetrics metrics,
                                   ErrorSerializer serializer) {
        this(resolver, logger, metrics, serializer, DebugInfo.NONE, DEFAULT_ORDER);
    }

    public Guard4jExceptionHandler(ErrorResolver resolver,
                                   ErrorLogger logger,
                                   ErrorMetrics metrics,
                                   ErrorSerializer serializer,
                                   DebugInfo debugInfo,
                                   int order) {
        super(resolver, logger, metrics, serializer, debugInfo);
        this.order = order;
    }

    @Override
    public int getOrder() {
        return order;
    }

    // ─── Guard4j ──────────────────────────────────────────────────────────────

    @ExceptionHandler(Guard4jException.class)
    public ResponseEntity<ErrorResponse> handle(Guard4jException ex, HttpServletRequest req) {
        return processException(ex, req);
    }

    // ─── Validation ───────────────────────────────────────────────────────────

    // 422 — @Valid on request body; class-level constraints have an empty path
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handle(MethodArgumentNotValidException ex,
                                                HttpServletRequest req) {
        var fields = ex.getBindingResult().getAllErrors().stream()
            .map(Guard4jExceptionHandler::fieldError)
            .toList();
        return processValidation(CoreError.VALIDATION_FAILED, ex, fields, req);
    }

    // 422 — constraints on controller method parameters (Spring's built-in method validation). It also
    // replaces MethodArgumentNotValidException as soon as a parameter of the method has a constraint.
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handle(HandlerMethodValidationException ex,
                                                HttpServletRequest req) {
        if (ex.isForReturnValue()) {
            return processException(ex, req);   // the application's fault, not the client's: 500
        }
        var fields = new ArrayList<ErrorResponse.FieldError>();
        for (var result : ex.getParameterValidationResults()) {
            if (result instanceof ParameterErrors bean) {
                bean.getAllErrors().forEach(e -> fields.add(fieldError(e)));
            } else {
                var name = Objects.toString(result.getMethodParameter().getParameterName(), "");
                result.getResolvableErrors().forEach(e -> fields.add(
                    new ErrorResponse.FieldError(constraintName(e), name)));
            }
        }
        ex.getCrossParameterValidationResults().forEach(e -> fields.add(
            new ErrorResponse.FieldError(constraintName(e), "")));
        return processValidation(CoreError.VALIDATION_FAILED, ex, fields, req);
    }

    /** A constraint on the whole object has an empty path. */
    private static ErrorResponse.FieldError fieldError(ObjectError error) {
        return error instanceof FieldError field
            ? new ErrorResponse.FieldError(field.getCode(), field.getField())
            : new ErrorResponse.FieldError(error.getCode(), "");
    }

    /** The constraint's simple name, as in {@link ObjectError#getCode()}: the least specific code. */
    private static String constraintName(MessageSourceResolvable error) {
        var codes = error.getCodes();
        return codes == null || codes.length == 0 ? null : codes[codes.length - 1];
    }

    // ConstraintViolationException (@Validated): Guard4jConstraintViolationHandler, only with Bean Validation
}
