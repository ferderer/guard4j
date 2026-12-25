package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.api.ErrorResponse;
import dev.guard4j.CoreError;
import dev.guard4j.error.FieldError;
import dev.guard4j.error.Guard4jException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.Ordered;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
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

    // ─── Guard4j ──────────────────────────────────────────────────────────────

    @ExceptionHandler(Guard4jException.class)
    public ResponseEntity<ErrorResponse> handle(Guard4jException ex, HttpServletRequest req) {
        return handling.processException(ex, req);
    }

    // ─── Validation ───────────────────────────────────────────────────────────

    // 422 — @Valid on request body; class-level constraints have an empty path
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handle(MethodArgumentNotValidException ex,
                                                HttpServletRequest req) {
        var fields = ex.getBindingResult().getAllErrors().stream()
            .map(Guard4jExceptionHandler::fieldError)
            .toList();
        return handling.process(CoreError.VALIDATION_FAILED, ex, req, Map.of(), fields);
    }

    // 422 — constraints on controller method parameters (Spring's built-in method validation). It also
    // replaces MethodArgumentNotValidException as soon as a parameter of the method has a constraint.
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handle(HandlerMethodValidationException ex,
                                                HttpServletRequest req) {
        if (ex.isForReturnValue()) {
            return handling.processException(ex, req);   // the application's fault, not the client's: 500
        }
        var fields = new ArrayList<FieldError>();
        for (var result : ex.getParameterValidationResults()) {
            var element = element(result);
            if (result instanceof ParameterErrors bean) {
                bean.getAllErrors().forEach(e -> fields.add(fieldError(e, element)));
            } else {
                var name = Objects.toString(result.getMethodParameter().getParameterName(), "") + element;
                result.getResolvableErrors().forEach(e -> fields.add(
                    new FieldError(constraintName(e), name)));
            }
        }
        ex.getCrossParameterValidationResults().forEach(e -> fields.add(
            new FieldError(constraintName(e), "")));
        return handling.process(CoreError.VALIDATION_FAILED, ex, req, Map.of(), fields);
    }

    /** A constraint on the whole object has an empty path. */
    private static FieldError fieldError(ObjectError error) {
        return fieldError(error, "");
    }

    /** Inside an element of a validated container, the path starts with the element: {@code [2].url}. */
    private static FieldError fieldError(ObjectError error, String element) {
        if (!(error instanceof org.springframework.validation.FieldError field)) {
            return new FieldError(error.getCode(), element);
        }
        return new FieldError(field.getCode(),
            element.isEmpty() || field.getField().isEmpty() ? element + field.getField() : element + "." + field.getField());
    }

    /** {@code [index]}, {@code [key]} or {@code []} for an element of a list, a map or another container. */
    private static String element(ParameterValidationResult result) {
        if (result.getContainer() == null && result.getContainerIndex() == null && result.getContainerKey() == null) {
            return "";
        }
        var index = result.getContainerIndex() != null ? result.getContainerIndex() : result.getContainerKey();
        return "[" + (index == null ? "" : index) + "]";
    }

    /** The constraint's simple name, as in {@link ObjectError#getCode()}: the least specific code. */
    private static String constraintName(MessageSourceResolvable error) {
        var codes = error.getCodes();
        return codes == null || codes.length == 0 ? null : codes[codes.length - 1];
    }

    // ConstraintViolationException (@Validated): Guard4jConstraintViolationHandler, only with Bean Validation
}
