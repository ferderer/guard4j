package dev.guard4j.spring.autoconfigure;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import static dev.guard4j.spring.autoconfigure.WebHandlerTestApp.send;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code guard4j.web.handler-order} and {@code guard4j.web.handle-spring-exceptions} (fix 9),
 * against a real server so that the ERROR dispatch to /error happens.
 */
class WebHandlerPropertiesIT {

    @Nested
    @SpringBootTest(classes = WebHandlerTestApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    class DefaultOrder {

        @Value("${local.server.port}")
        int port;

        @Test
        void guard4jHandlesBeforeTheApplicationAdvice() throws Exception {
            var response = send(port, "GET", "/illegal-state");
            assertThat(response.statusCode()).isEqualTo(500);
            assertThat(response.body()).contains("\"name\":\"INTERNAL_ERROR\"");
        }
    }

    @Nested
    @SpringBootTest(classes = WebHandlerTestApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = "guard4j.web.handler-order=10")
    class LowerPrecedence {

        @Value("${local.server.port}")
        int port;

        @Test
        void applicationAdviceWithHigherPrecedenceHandlesFirst() throws Exception {
            var response = send(port, "GET", "/illegal-state");
            assertThat(response.statusCode()).isEqualTo(418);
            assertThat(response.body()).isEqualTo("application");
        }
    }

    @Nested
    @SpringBootTest(classes = WebHandlerTestApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = {"guard4j.web.handle-spring-exceptions=false", "guard4j.web.handler-order=-100"})
    class OnlyGuard4jExceptions {

        @Value("${local.server.port}")
        int port;

        @Test
        void applicationAdviceGetsOtherExceptions() throws Exception {
            var response = send(port, "GET", "/illegal-state");
            assertThat(response.statusCode()).isEqualTo(418);
        }

        @Test
        void guard4jExceptionsAreStillHandled() throws Exception {
            var response = send(port, "GET", "/guard4j");
            assertThat(response.statusCode()).isEqualTo(404);
            assertThat(response.body()).contains("\"name\":\"RESOURCE_NOT_FOUND\"");
        }

        /** Spring's DefaultHandlerExceptionResolver sets 405, then /error renders the Guard4j body. */
        @Test
        void springMvcExceptionIsRenderedByTheErrorController() throws Exception {
            var response = send(port, "DELETE", "/guard4j");
            assertThat(response.statusCode()).isEqualTo(405);
            assertThat(response.body()).contains("\"name\":\"METHOD_NOT_ALLOWED\"");
        }

        @Test
        void aNotFoundOfTheApplicationStaysResourceNotFoundOnTheErrorPage() throws Exception {
            var response = send(port, "GET", "/missing");
            assertThat(response.statusCode()).isEqualTo(404);
            assertThat(response.body()).contains("\"name\":\"RESOURCE_NOT_FOUND\"");
        }

        @Test
        void unhandledExceptionReachesTheErrorController() throws Exception {
            var response = send(port, "GET", "/unhandled");
            assertThat(response.statusCode()).isEqualTo(500);
            assertThat(response.body()).contains("\"name\":\"INTERNAL_ERROR\"");
        }
    }
}
