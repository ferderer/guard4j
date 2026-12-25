package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.error.SpringError;
import dev.guard4j.CoreError;
import dev.guard4j.error.Categorizable;
import dev.guard4j.error.Category;
import dev.guard4j.error.Severable;
import dev.guard4j.error.Severity;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fix 15: a status that reaches /error without an exception keeps its value.
 */
class StatusWithoutExceptionTest {

    @Test
    void aStatusWithOneGeneralMeaningUsesThatError() {
        var expected = Map.ofEntries(
            Map.entry(400, SpringError.BAD_REQUEST),
            Map.entry(401, CoreError.AUTHENTICATION_REQUIRED),
            Map.entry(403, CoreError.ACCESS_DENIED),
            Map.entry(404, CoreError.RESOURCE_NOT_FOUND),
            Map.entry(405, SpringError.METHOD_NOT_ALLOWED),
            Map.entry(406, SpringError.NOT_ACCEPTABLE),
            Map.entry(409, CoreError.RESOURCE_CONFLICT),
            Map.entry(410, CoreError.RESOURCE_GONE),
            Map.entry(413, SpringError.PAYLOAD_TOO_LARGE),
            Map.entry(415, SpringError.UNSUPPORTED_MEDIA_TYPE),
            Map.entry(429, CoreError.RATE_LIMIT_EXCEEDED),
            Map.entry(500, CoreError.INTERNAL_ERROR),
            Map.entry(501, SpringError.NOT_IMPLEMENTED),
            Map.entry(502, CoreError.EXTERNAL_SERVICE_ERROR),
            Map.entry(503, SpringError.SERVICE_UNAVAILABLE),
            Map.entry(504, CoreError.EXTERNAL_SERVICE_TIMEOUT));

        expected.forEach((status, error) -> {
            assertThat(SpringErrorResolver.forStatus(status)).isEqualTo(error);
            assertThat(error.httpStatus().value()).isEqualTo(status);
        });
    }

    /** VALIDATION_FAILED, BUSINESS_RULE_VIOLATION and OPERATION_NOT_ALLOWED share 422. */
    @Test
    void aStatusWithSeveralCandidatesKeepsItsValue() {
        assertThat(SpringErrorResolver.forStatus(422).name()).isEqualTo("HTTP_422");
    }

    @Test
    void otherStatusesKeepTheirValue() {
        var teapot = SpringErrorResolver.forStatus(418);
        assertThat(teapot.httpStatus().value()).isEqualTo(418);
        assertThat(teapot.name()).isEqualTo("HTTP_418");
        assertThat(teapot.code()).isEqualTo("http-418");
        assertThat(teapot.message()).isEqualTo("I'm a teapot");
        assertThat(((Categorizable) teapot).category()).isEqualTo(Category.VALIDATION);
        assertThat(((Severable) teapot).severity()).isEqualTo(Severity.INFO);

        var server = SpringErrorResolver.forStatus(507);
        assertThat(server.httpStatus().value()).isEqualTo(507);
        assertThat(((Categorizable) server).category()).isEqualTo(Category.INTERNAL);
        assertThat(((Severable) server).severity()).isEqualTo(Severity.ERROR);
    }

    @Test
    void fallbackIsSerializedLikeAnyOtherError() {
        assertThat(ErrorDimensions.of(new HttpStatusError(418)))
            .containsEntry("name", "HTTP_418")
            .containsEntry("category", Category.VALIDATION)
            .doesNotContainKeys("status", "httpStatus", "severity");
    }
}
