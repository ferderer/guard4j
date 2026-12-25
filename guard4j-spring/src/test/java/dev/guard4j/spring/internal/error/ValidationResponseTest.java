package dev.guard4j.spring.internal.error;

import java.util.Map;
import dev.guard4j.spring.api.ErrorResponse;
import dev.guard4j.spring.error.SpringError;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.validation.annotation.Validated;
import org.springframework.validation.beanvalidation.MethodValidationInterceptor;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Field validation answers 422 with the error that matches the exception (fix 11, ADR-007).
 * Requests that cannot be read at all (malformed JSON, type mismatch) stay 400.
 */
class ValidationResponseTest {

    record Signup(@NotBlank String email) {}

    @Validated
    static class Signups {
        @NotBlank
        public String create(@Valid Signup signup) {
            return "";
        }
    }

    void signup(Signup body) {}

    private final Guard4jExceptionHandler handler = new Guard4jExceptionHandler(new Guard4jErrorHandling(new SpringErrorResolver(), new LevelCategoryErrorLogger(Map.of()), error -> {}, new DebugInfo(false, false)), -100);

    @Test
    void invalidRequestBodyIs422WithItsFields() throws NoSuchMethodException {
        var binding = new BeanPropertyBindingResult(new Signup(""), "signup");
        binding.rejectValue("email", "NotBlank");
        var parameter = new MethodParameter(getClass().getDeclaredMethod("signup", Signup.class), 0);

        var response = handler.handle(new MethodArgumentNotValidException(parameter, binding),
            new MockHttpServletRequest("POST", "/signup"));

        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(response.getBody().status()).isEqualTo(422);
        assertThat(response.getBody().error()).containsEntry("name", "VALIDATION_FAILED");
        assertThat(response.getBody().fields()).singleElement()
            .satisfies(field -> assertThat(field.path()).isEqualTo("email"));
    }

    private org.springframework.http.ResponseEntity<ErrorResponse> create(String email) {
        var factory = new ProxyFactory(new Signups());
        factory.addAdvice(new MethodValidationInterceptor());
        var proxy = (Signups) factory.getProxy();
        var violation = assertThrows(ConstraintViolationException.class, () -> proxy.create(new Signup(email)));
        var constraintHandler = new Guard4jConstraintViolationHandler(new Guard4jErrorHandling(new SpringErrorResolver(), new LevelCategoryErrorLogger(Map.of()), error -> {}, new DebugInfo(false, false)), -100);
        return constraintHandler.handle(violation, violation, new MockHttpServletRequest());
    }

    @Test
    void invalidParameterPathStartsAtTheObject() {
        var response = create("");
        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(response.getBody().status()).isEqualTo(422);
        assertThat(response.getBody().error()).containsEntry("name", "VALIDATION_FAILED");
        assertThat(response.getBody().fields()).containsExactly(new dev.guard4j.error.FieldError("NotBlank", "email"));
    }

    @Test
    void invalidReturnValueIsInternal() {
        var response = create("user@example.org");
        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody().status()).isEqualTo(500);
        assertThat(response.getBody().error()).containsEntry("name", "INTERNAL_ERROR");
        assertThat(response.getBody().fields()).isEmpty();
        assertThat(response.getBody().data()).isEmpty();
    }

    @Test
    void unreadableRequestsStay400() {
        assertThat(SpringError.MESSAGE_NOT_READABLE.httpStatus().value()).isEqualTo(400);
        assertThat(SpringError.TYPE_MISMATCH.httpStatus().value()).isEqualTo(400);
        assertThat(SpringError.MISSING_PARAMETER.httpStatus().value()).isEqualTo(400);
    }
}
