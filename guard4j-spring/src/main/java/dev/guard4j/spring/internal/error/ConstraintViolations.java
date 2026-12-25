package dev.guard4j.spring.internal.error;

import dev.guard4j.error.FieldError;
import dev.guard4j.spring.api.FieldErrors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;

import java.util.List;

/**
 * Whether a {@link ConstraintViolationException} is the client's fault (ADR-007): only if every violation
 * concerns a method parameter. A return value, or an object the application validated itself, is not input.
 *
 * <p>Next to {@link Guard4jConstraintViolationHandler} and {@link FieldErrors} the only class that
 * references Bean Validation, which is optional.
 */
final class ConstraintViolations {

    private ConstraintViolations() {
    }

    static boolean isViolation(Throwable ex) {
        return ex instanceof ConstraintViolationException;
    }

    /** Whether every violation concerns a method parameter; false without violations. */
    static boolean isInput(Throwable ex) {
        var violations = ((ConstraintViolationException) ex).getConstraintViolations();
        return violations != null && !violations.isEmpty()
            && violations.stream().allMatch(ConstraintViolations::isInput);
    }

    /** The invalid input as {@link FieldErrors} renders it; empty if any violation is not input. */
    static List<FieldError> inputFields(Throwable ex) {
        return isInput(ex) ? FieldErrors.of(((ConstraintViolationException) ex).getConstraintViolations()) : List.of();
    }

    private static boolean isInput(ConstraintViolation<?> violation) {
        boolean input = false;
        for (var node : violation.getPropertyPath()) {
            if (node.getKind() == ElementKind.RETURN_VALUE) {
                return false;
            }
            input |= node.getKind() == ElementKind.PARAMETER || node.getKind() == ElementKind.CROSS_PARAMETER;
        }
        return input;
    }
}
