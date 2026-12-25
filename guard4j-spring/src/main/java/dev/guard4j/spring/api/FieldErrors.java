package dev.guard4j.spring.api;

import dev.guard4j.error.FieldError;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The fields of an {@link ErrorResponse} from Bean Validation violations, for an application that
 * validates an object itself, for example after checking a token:
 * <pre>{@code
 * var violations = validator.validate(claims);
 * if (!violations.isEmpty()) {
 *     var error = new Guard4jException(CoreError.VALIDATION_FAILED);
 *     FieldErrors.of(violations).forEach(field -> error.field(field.code(), field.path()));
 *     throw error;
 * }
 * }</pre>
 *
 * <p>Guard4j renders {@code @Validated} method parameters the same way. Needs Bean Validation on the
 * classpath; Guard4j loads this class only when it is there.
 */
public final class FieldErrors {

    private FieldErrors() {
    }

    /**
     * One field per violation, in the order of the set. {@code code} is the simple name of the
     * constraint annotation, such as {@code NotBlank}. {@code path} is written as the client sent the
     * value: {@code urls[0]}, {@code candidates[2].url}, {@code aiParts[key]}, {@code tags[]} for an
     * element of a set; empty for a constraint on the whole object. A method parameter is named only if
     * the violation concerns the parameter itself or one of its elements; inside an object the path
     * starts at the object, as for {@code @Valid} on a request body.
     *
     * @param violations the violations, e.g. from {@code Validator.validate}
     * @return the fields, never null
     */
    public static List<FieldError> of(Set<? extends ConstraintViolation<?>> violations) {
        var fields = new ArrayList<FieldError>(violations.size());
        for (var violation : violations) {
            fields.add(new FieldError(
                violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName(),
                path(violation.getPropertyPath())));
        }
        return fields;
    }

    private static String path(Path path) {
        var nodes = new ArrayList<Path.Node>();
        for (var node : path) {
            if (node.getKind() == ElementKind.METHOD || node.getKind() == ElementKind.CONSTRUCTOR) {
                nodes.clear();   // the method is not part of the input
            } else {
                nodes.add(node);
            }
        }
        if (!nodes.isEmpty() && isExecutablePart(nodes.getFirst()) && intoObject(nodes)) {
            nodes.removeFirst();
        }
        var rendered = new StringBuilder();
        for (var node : nodes) {
            if (node.isInIterable()) {
                var index = node.getIndex() != null ? node.getIndex() : node.getKey();
                rendered.append('[').append(index == null ? "" : index).append(']');
            }
            var name = node.getName();
            if (name != null && !name.startsWith("<")
                && (node.getKind() == ElementKind.PROPERTY || node.getKind() == ElementKind.PARAMETER)) {
                if (!rendered.isEmpty()) {
                    rendered.append('.');
                }
                rendered.append(name);
            }
        }
        return rendered.toString();
    }

    private static boolean isExecutablePart(Path.Node node) {
        return switch (node.getKind()) {
            case PARAMETER, CROSS_PARAMETER, RETURN_VALUE -> true;
            default -> false;
        };
    }

    /** Whether the violation lies inside the object rather than on the parameter or its elements. */
    private static boolean intoObject(List<Path.Node> nodes) {
        return nodes.stream().skip(1)
            .anyMatch(node -> node.getKind() == ElementKind.PROPERTY || node.getKind() == ElementKind.BEAN);
    }
}
