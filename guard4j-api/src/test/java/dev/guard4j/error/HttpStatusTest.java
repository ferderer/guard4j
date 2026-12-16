package dev.guard4j.error;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class HttpStatusTest {

    @Test
    void shouldCreateCustomStatus() {
        HttpStatus custom = HttpStatus.of(418, "I'm a teapot");

        assertThat(custom.value()).isEqualTo(418);
        assertThat(custom.reason()).isEqualTo("I'm a teapot");
    }

    @Test
    void shouldCompareByValue() {
        HttpStatus status1 = HttpStatus.of(404, "Not Found");
        HttpStatus status2 = HttpStatus.of(404, "Resource Not Found");
        HttpStatus status3 = HttpStatus.of(500, "Internal Server Error");

        assertThat(status1)
            .isEqualTo(status2)
            .isNotEqualTo(status3)
            .hasSameHashCodeAs(status2);
    }

    @Test
    void shouldProvideReadableToString() {
        assertThat(HttpStatus.of(404, "Not Found")).hasToString("404 Not Found");
    }

    @Test
    void shouldHaveCorrectPredefinedStatuses() {
        assertThat(HttpStatus.BAD_REQUEST.value()).isEqualTo(400);
        assertThat(HttpStatus.NOT_FOUND.value()).isEqualTo(404);
        assertThat(HttpStatus.INTERNAL_SERVER_ERROR.value()).isEqualTo(500);
        assertThat(HttpStatus.TOO_MANY_REQUESTS.value()).isEqualTo(429);
    }
}
