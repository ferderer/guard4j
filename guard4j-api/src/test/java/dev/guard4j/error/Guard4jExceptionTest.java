package dev.guard4j.error;

import dev.guard4j.Guard4jError;

import java.math.BigDecimal;
import java.util.AbstractMap.SimpleEntry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

class Guard4jExceptionTest {

    private static final TestError TEST_ERROR = new TestError();

    enum Kind { A, B }

    record Finding(String rule, int line) {}

    @Test
    void shouldCreateWithError() {
        Guard4jException exception = new Guard4jException(TEST_ERROR);

        assertThat(exception.error()).isEqualTo(TEST_ERROR);
        assertThat(exception.getMessage()).isEqualTo("Test error occurred");
        assertThat(exception.getCause()).isNull();
        assertThat(exception.exposed()).isEmpty();
        assertThat(exception.logContext()).isEmpty();
        assertThat(exception.fields()).isEmpty();
    }

    @Test
    void shouldCreateWithErrorAndCause() {
        RuntimeException cause = new RuntimeException("Original cause");
        Guard4jException exception = new Guard4jException(TEST_ERROR, cause);

        assertThat(exception.error()).isEqualTo(TEST_ERROR);
        assertThat(exception.getMessage()).isEqualTo("Test error occurred");
        assertThat(exception.getCause()).isEqualTo(cause);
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
    void exposesTheAllowedTypesInTheOrderOfTheCalls() {
        var finding = new Finding("TAKE_REQUIRED", 7);
        var exception = new Guard4jException(TEST_ERROR)
            .expose("slug", "radar-1")
            .expose("amount", new BigDecimal("100.50"))
            .expose("count", 3)
            .expose("final", true)
            .expose("kind", Kind.A)
            .expose("finding", finding)
            .expose("findings", List.of(finding))
            .expose("none", (String) null);

        assertThat(exception.exposed()).containsExactly(
            Map.entry("slug", "radar-1"),
            Map.entry("amount", new BigDecimal("100.50")),
            Map.entry("count", 3),
            Map.entry("final", true),
            Map.entry("kind", Kind.A),
            Map.entry("finding", finding),
            Map.entry("findings", List.of(finding)),
            new SimpleEntry<>("none", null));
        assertThat(exception.logContext()).isEmpty();
    }

    @Test
    void collectionTakesAllowedElementsAndNull() {
        var exception = new Guard4jException(TEST_ERROR)
            .expose("mixed", Arrays.asList("a", 1, false, Kind.B, new Finding("x", 1), null))
            .expose("set", Set.of("a"))
            .expose("none", (List<String>) null);

        assertThat(exception.exposed())
            .containsEntry("mixed", Arrays.asList("a", 1, false, Kind.B, new Finding("x", 1), null))
            .containsEntry("set", List.of("a"))
            .containsEntry("none", null);
    }

    @Test
    void collectionWithAnotherElementFailsAtTheCall() {
        var exception = new Guard4jException(TEST_ERROR);
        List<Object> values = List.of("ok", new IllegalStateException("s3cret"));

        assertThatThrownBy(() -> exception.expose("causes", values))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("causes")
            .hasMessageContaining("java.lang.IllegalStateException")
            .hasMessageNotContaining("s3cret");
        assertThat(exception.exposed()).isEmpty();
    }

    @Test
    void collectionIsCopiedWhenExposed() {
        var values = new ArrayList<>(List.of("a"));
        var exception = new Guard4jException(TEST_ERROR).expose("values", values);
        values.add("b");

        assertThat(exception.exposed()).containsEntry("values", List.of("a"));
    }

    @Test
    void logContextIsSeparateFromExposed() {
        var exception = new Guard4jException(TEST_ERROR)
            .log("upstreamStatus", 503)
            .log("claim", "groups")
            .log("nothing", null)
            .expose("id", "7");

        assertThat(exception.logContext()).containsExactly(
            Map.entry("upstreamStatus", 503), Map.entry("claim", "groups"), new SimpleEntry<>("nothing", null));
        assertThat(exception.exposed()).containsExactly(Map.entry("id", "7"));
    }

    @Test
    void fieldsKeepTheirOrder() {
        var exception = new Guard4jException(TEST_ERROR)
            .field("NotBlank", "email")
            .field("Size", "name");

        assertThat(exception.fields())
            .containsExactly(new FieldError("NotBlank", "email"), new FieldError("Size", "name"));
    }

    @Test
    void shouldRejectNullKey() {
        var exception = new Guard4jException(TEST_ERROR);

        assertThatThrownBy(() -> exception.expose(null, "value"))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("key must not be null");
        assertThatThrownBy(() -> exception.expose(null, List.of()))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("key must not be null");
        assertThatThrownBy(() -> exception.log(null, "value"))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("key must not be null");
    }

    @Test
    void viewsAreUnmodifiable() {
        var exception = new Guard4jException(TEST_ERROR).expose("a", "1").log("b", "2").field("NotNull", "c");

        assertThatThrownBy(() -> exception.exposed().put("x", "y")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> exception.logContext().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> exception.fields().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void laterValueForTheSameKeyWins() {
        var exception = new Guard4jException(TEST_ERROR)
            .expose("key", "value1")
            .expose("key", "value2");

        assertThat(exception.exposed()).containsExactly(Map.entry("key", "value2"));
    }

    @Test
    void shouldReturnSameInstanceFromFluentMethods() {
        var exception = new Guard4jException(TEST_ERROR);

        assertThat(exception.expose("key", "value")).isSameAs(exception);
        assertThat(exception.log("key", "value")).isSameAs(exception);
        assertThat(exception.field("NotNull", "key")).isSameAs(exception);
    }

    @Test
    void toStringShowsNoContext() {
        var exception = new Guard4jException(TEST_ERROR)
            .expose("userId", "user123")
            .log("upstream", "s3cret")
            .field("NotBlank", "email");

        assertThat(exception.toString())
            .isEqualTo("Guard4jException{error=TEST_ERROR, message='Test error occurred'}")
            .doesNotContain("user123", "s3cret", "email");
    }

    /** An application's own exception keeps its name wherever it is printed. */
    @Test
    void aSubclassUsesTheSameChannels() {
        class AppException extends Guard4jException {
            AppException() {
                super(TEST_ERROR);
            }
        }

        var exception = new AppException().expose("id", 7).log("claim", "groups");

        assertThat(exception.exposed()).containsEntry("id", 7);
        assertThat(exception.logContext()).containsEntry("claim", "groups");
        assertThat(exception).hasToString("AppException{error=TEST_ERROR, message='Test error occurred'}");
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
