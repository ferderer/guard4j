package dev.guard4j.spring.api;

import dev.guard4j.error.FieldError;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What an application gets that validates an object itself. */
class FieldErrorsTest {

    record Part(@NotBlank String url) {}

    record Token(@NotBlank String subject, List<@Valid Part> parts, Map<String, @NotBlank String> aiParts) {}

    @Test
    void pathsStartAtTheObjectAndCodesAreConstraintNames() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var violations = factory.getValidator().validate(
                new Token("", List.of(new Part("x"), new Part("")), Map.of("summary", "")));

            assertThat(FieldErrors.of(violations)).containsExactlyInAnyOrder(
                new FieldError("NotBlank", "subject"),
                new FieldError("NotBlank", "parts[1].url"),
                new FieldError("NotBlank", "aiParts[summary]"));
        }
    }

    @Test
    void noViolationsAreNoFields() {
        assertThat(FieldErrors.of(java.util.Set.of())).isEmpty();
    }
}
