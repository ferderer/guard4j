package dev.guard4j.spring.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import static dev.guard4j.spring.autoconfigure.WebHandlerTestApp.send;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fix 15: a filter that calls sendError without an exception gets its status back,
 * with a matching Guard4j body (real server, so the ERROR dispatch to /error happens).
 */
@SpringBootTest(classes = WebHandlerTestApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ErrorStatusIT {

    @Value("${local.server.port}")
    int port;

    @Test
    void mappedStatusKeepsItsValue() throws Exception {
        var response = send(port, "GET", "/status/429");
        assertThat(response.statusCode()).isEqualTo(429);
        assertThat(response.body()).contains("\"name\":\"RATE_LIMIT_EXCEEDED\"");
    }

    @Test
    void unmappedStatusKeepsItsValue() throws Exception {
        var response = send(port, "GET", "/status/418");
        assertThat(response.statusCode()).isEqualTo(418);
        assertThat(response.body()).contains("\"name\":\"HTTP_418\"").contains("\"httpStatus\":418");
    }
}
