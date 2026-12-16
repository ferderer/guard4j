package dev.guard4j;

import dev.guard4j.error.Categorizable;
import dev.guard4j.error.Category;
import dev.guard4j.error.Severity;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class ErrorInterfacesTest {

    @Test
    void shouldDeriveRetryableFromCategory() {
        assertThat(new TestCategorizable(Category.SYSTEM).isRetryable()).isTrue();
        assertThat(new TestCategorizable(Category.EXTERNAL).isRetryable()).isTrue();

        assertThat(new TestCategorizable(Category.BUSINESS).isRetryable()).isFalse();
        assertThat(new TestCategorizable(Category.VALIDATION).isRetryable()).isFalse();
        assertThat(new TestCategorizable(Category.SECURITY).isRetryable()).isFalse();
        assertThat(new TestCategorizable(Category.INTERNAL).isRetryable()).isFalse();
    }

    /** ADR-002: internal failures that a retry cannot fix are INTERNAL, transient ones stay SYSTEM. */
    @Test
    void internalCoreErrorsAreNotRetryable() {
        assertThat(CoreError.INTERNAL_ERROR.category()).isEqualTo(Category.INTERNAL);
        assertThat(CoreError.CONFIGURATION_ERROR.category()).isEqualTo(Category.INTERNAL);
        assertThat(CoreError.INTERNAL_ERROR.isRetryable()).isFalse();
        assertThat(CoreError.RATE_LIMIT_EXCEEDED.isRetryable()).isTrue();
    }

    @Test
    void shouldConvertNameToClientCode() {
        assertThat(new TestError("AUTH_ACCESS_DENIED").code()).isEqualTo("auth-access-denied");
    }

    /** In a Turkish locale, "I".toLowerCase() is a dotless ı. */
    @Test
    void codesDoNotDependOnTheDefaultLocale() {
        var previous = java.util.Locale.getDefault();
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(new TestError("INVALID_INPUT").code()).isEqualTo("invalid-input");
        } finally {
            java.util.Locale.setDefault(previous);
        }
        assertThat(new TestError("VALIDATION_FAILED").code()).isEqualTo("validation-failed");
        assertThat(new TestError("ERROR").code()).isEqualTo("error");
    }

    @Test
    void coreErrorShouldImplementAllInterfaces() {
        CoreError error = CoreError.RESOURCE_NOT_FOUND;

        // Guard4jError
        assertThat(error.name()).isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(error.message()).isEqualTo("Resource not found");
        assertThat(error.code()).isEqualTo("resource-not-found");

        // WebError
        assertThat(error.httpStatus().value()).isEqualTo(404);

        // Categorizable
        assertThat(error.category()).isEqualTo(Category.BUSINESS);
        assertThat(error.isRetryable()).isFalse();

        // Severable
        assertThat(error.severity()).isEqualTo(Severity.INFO);
    }

    // Minimal test helpers — each implements only one interface
    private record TestError(String name) implements Guard4jError {
        @Override
        public String message() {
            return "test";
        }
    }

    private record TestCategorizable(Category category) implements Categorizable {
    }
}
