package dev.guard4j.spring.error;

import dev.guard4j.CoreError;
import dev.guard4j.error.Categorizable;
import dev.guard4j.error.Category;
import dev.guard4j.error.Severable;
import dev.guard4j.error.Severity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fix 15: a status that reaches /error without an exception keeps its value.
 */
class StatusWithoutExceptionTest {

    @Test
    void knownStatusesUseTheirSpringError() {
        assertThat(SpringError.forStatus(400)).isEqualTo(SpringError.BAD_REQUEST);
        assertThat(SpringError.forStatus(401)).isEqualTo(CoreError.AUTHENTICATION_REQUIRED);
        assertThat(SpringError.forStatus(413)).isEqualTo(SpringError.PAYLOAD_TOO_LARGE);
        assertThat(SpringError.forStatus(429)).isEqualTo(CoreError.RATE_LIMIT_EXCEEDED);
        assertThat(SpringError.forStatus(503)).isEqualTo(SpringError.SERVICE_UNAVAILABLE);
        assertThat(SpringError.forStatus(null)).isEqualTo(CoreError.INTERNAL_ERROR);
    }

    @Test
    void otherStatusesKeepTheirValue() {
        var teapot = SpringError.forStatus(418);
        assertThat(teapot.httpStatus().value()).isEqualTo(418);
        assertThat(teapot.name()).isEqualTo("HTTP_418");
        assertThat(teapot.code()).isEqualTo("http-418");
        assertThat(teapot.message()).isEqualTo("I'm a teapot");
        assertThat(((Categorizable) teapot).category()).isEqualTo(Category.VALIDATION);
        assertThat(((Severable) teapot).severity()).isEqualTo(Severity.INFO);

        var server = SpringError.forStatus(507);
        assertThat(server.httpStatus().value()).isEqualTo(507);
        assertThat(((Categorizable) server).category()).isEqualTo(Category.INTERNAL);
        assertThat(((Severable) server).severity()).isEqualTo(Severity.ERROR);
    }

    @Test
    void fallbackIsSerializedLikeAnyOtherError() {
        assertThat(ErrorDimensions.of(new HttpStatusError(418)))
            .containsEntry("name", "HTTP_418")
            .containsEntry("httpStatus", 418)
            .containsEntry("category", Category.VALIDATION)
            .doesNotContainKey("status");
    }
}
