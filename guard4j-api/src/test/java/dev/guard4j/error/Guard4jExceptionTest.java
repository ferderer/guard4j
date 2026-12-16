package dev.guard4j.error;

import dev.guard4j.Guard4jError;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

class Guard4jExceptionTest {

    private static final TestError TEST_ERROR = new TestError();

    @Test
    void shouldCreateWithError() {
        Guard4jException exception = new Guard4jException(TEST_ERROR);

        assertThat(exception.error()).isEqualTo(TEST_ERROR);
        assertThat(exception.getMessage()).isEqualTo("Test error occurred");
        assertThat(exception.getCause()).isNull();
        assertThat(exception.data()).isEmpty();
    }

    @Test
    void shouldCreateWithErrorAndCause() {
        RuntimeException cause = new RuntimeException("Original cause");
        Guard4jException exception = new Guard4jException(TEST_ERROR, cause);

        assertThat(exception.error()).isEqualTo(TEST_ERROR);
        assertThat(exception.getMessage()).isEqualTo("Test error occurred");
        assertThat(exception.getCause()).isEqualTo(cause);
        assertThat(exception.data()).isEmpty();
    }

    @Test
    void shouldRejectNullError() {
        assertThatThrownBy(() -> new Guard4jException(null))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("error must not be null");

        var cause = new RuntimeException();
        assertThatThrownBy(() -> new Guard4jException(null, cause))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("error must not be null");
    }

    @Test
    void shouldAddDataFluently() {
        Guard4jException exception = new Guard4jException(TEST_ERROR)
            .with("userId", "user123")
            .with("operation", "transfer")
            .with("amount", 100.50)
            .with("nullValue", null);

        assertThat(exception.data())
            .hasSize(4)
            .containsEntry("userId", "user123")
            .containsEntry("operation", "transfer")
            .containsEntry("amount", 100.50)
            .containsEntry("nullValue", null);
    }

    @Test
    void shouldRejectNullDataKey() {
        Guard4jException exception = new Guard4jException(TEST_ERROR);

        assertThatThrownBy(() -> exception.with(null, "value"))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("data key must not be null");
    }

    @Test
    void shouldAllowDataKeyOverwrite() {
        Guard4jException exception = new Guard4jException(TEST_ERROR)
            .with("key", "value1")
            .with("key", "value2");

        assertThat(exception.data())
            .hasSize(1)
            .containsEntry("key", "value2");
    }

    @Test
    void shouldReturnSameInstanceFromFluentMethods() {
        Guard4jException exception = new Guard4jException(TEST_ERROR);
        Guard4jException result = exception.with("key", "value");

        assertThat(result).isSameAs(exception);
    }

    @Test
    void shouldPreserveCauseInFluentMethods() {
        RuntimeException cause = new RuntimeException("Original cause");
        Guard4jException exception = new Guard4jException(TEST_ERROR, cause)
            .with("key", "value");

        assertThat(exception.getCause()).isEqualTo(cause);
    }

    @Test
    void shouldProvideReadableToString() {
        Guard4jException exception = new Guard4jException(TEST_ERROR)
            .with("userId", "user123");

        String toString = exception.toString();

        assertThat(toString)
            .contains("Guard4jException")
            .contains("error=TEST_ERROR")
            .contains("message='Test error occurred'")
            .contains("data={userId=user123}");
    }

    @Test
    void shouldOmitEmptyDataInToString() {
        Guard4jException exception = new Guard4jException(TEST_ERROR);

        String toString = exception.toString();

        assertThat(toString)
            .contains("Guard4jException")
            .contains("error=TEST_ERROR")
            .contains("message='Test error occurred'")
            .doesNotContain("data=");
    }

    // Minimal Guard4jError implementation — no WebError, no Categorizable, no Severable
    private static class TestError implements Guard4jError {
        @Override
        public String name() {
            return "TEST_ERROR";
        }

        @Override
        public String message() {
            return "Test error occurred";
        }
    }
}
