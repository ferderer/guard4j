package dev.guard4j.spring.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import static dev.guard4j.spring.autoconfigure.WebHandlerTestApp.send;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exceptions without their own SpringError keep the status Spring gives them (ErrorResponse,
 * {@code @ResponseStatus}), and the headers Spring attaches survive (review 2, findings 2 and 4).
 */
@SpringBootTest(classes = WebHandlerTestApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SpringHttpContractIT {

    @Value("${local.server.port}")
    int port;

    @Test
    void missingStaticResourceIs404() throws Exception {
        var response = send(port, "GET", "/no-such-resource.txt");
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("\"name\":\"ENDPOINT_NOT_FOUND\"");
    }

    @Test
    void responseStatusExceptionKeepsItsStatus() throws Exception {
        var response = send(port, "GET", "/gone");
        assertThat(response.statusCode()).isEqualTo(410);
        assertThat(response.body()).contains("\"name\":\"RESOURCE_GONE\"");
    }

    @Test
    void aNotFoundOfTheApplicationIsNotAMissingEndpoint() throws Exception {
        var response = send(port, "GET", "/missing");
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("\"name\":\"RESOURCE_NOT_FOUND\"");
    }

    @Test
    void responseStatusAnnotationIsHonoured() throws Exception {
        var response = send(port, "GET", "/payment-required");
        assertThat(response.statusCode()).isEqualTo(402);
        assertThat(response.body()).contains("\"name\":\"HTTP_402\"");
    }

    /** An object the application validated itself is not input of the client (ADR-007). */
    @Test
    void aViolationWithoutAParameterIsInternalInAController() throws Exception {
        assertInternalError("/invalid-object");
    }

    @Test
    void aViolationWithoutAParameterIsInternalOnTheErrorPage() throws Exception {
        assertInternalError("/filter/invalid-object");
    }

    private void assertInternalError(String path) throws Exception {
        var response = send(port, "GET", path);
        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).contains("\"name\":\"INTERNAL_ERROR\"").contains("\"fields\":[]")
            .doesNotContain("title");
    }

    @Test
    void methodNotAllowedKeepsTheAllowHeader() throws Exception {
        var response = send(port, "DELETE", "/guard4j");
        assertThat(response.statusCode()).isEqualTo(405);
        assertThat(response.headers().firstValue("Allow")).hasValueSatisfying(allow -> assertThat(allow).contains("GET"));
    }
}
