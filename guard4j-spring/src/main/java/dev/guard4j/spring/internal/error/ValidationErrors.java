package dev.guard4j.spring.internal.error;

import dev.guard4j.error.FieldError;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.util.ClassUtils;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.MethodValidationResult;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * What a validation exception says about the client's input, whichever way it reached Guard4j (ADR-007):
 * whether it is about input at all, and the invalid {@code fields} of the response (ADR-008).
 *
 * <p>Loads without Bean Validation, which is optional: only {@link ConstraintViolations} references it.
 */
final class ValidationErrors {

    private static final boolean BEAN_VALIDATION = ClassUtils.isPresent(
        "jakarta.validation.ConstraintViolationException", ValidationErrors.class.getClassLoader());

    private ValidationErrors() {
    }

    /** Whether {@link ConstraintViolations} can be asked about the exception. */
    static boolean isConstraintViolation(Throwable ex) {
        return BEAN_VALIDATION && ConstraintViolations.isViolation(ex);
    }

    /** The invalid input, empty for any other exception and for a violation that concerns no input. */
    static List<FieldError> fields(Throwable ex) {
        if (ex instanceof MethodArgumentNotValidException body) {
            return body.getBindingResult().getAllErrors().stream().map(error -> fieldError(error, "")).toList();
        }
        if (ex instanceof HandlerMethodValidationException method) {
            return method.isForReturnValue() ? List.of() : parameterFields(method);
        }
        return isConstraintViolation(ex) ? ConstraintViolations.inputFields(ex) : List.of();
    }

    private static List<FieldError> parameterFields(MethodValidationResult method) {
        var fields = new ArrayList<FieldError>();
        for (var result : method.getParameterValidationResults()) {
            var element = element(result);
            if (result instanceof ParameterErrors bean) {
                bean.getAllErrors().forEach(e -> fields.add(fieldError(e, element)));
            } else {
                var name = Objects.toString(result.getMethodParameter().getParameterName(), "") + element;
                result.getResolvableErrors().forEach(e -> fields.add(new FieldError(constraintName(e), name)));
            }
        }
        method.getCrossParameterValidationResults().forEach(e -> fields.add(new FieldError(constraintName(e), "")));
        return fields;
    }

    /**
     * A constraint on the whole object has an empty path. Inside an element of a validated container, the
     * path starts with the element: {@code [2].url}.
     */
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
}
