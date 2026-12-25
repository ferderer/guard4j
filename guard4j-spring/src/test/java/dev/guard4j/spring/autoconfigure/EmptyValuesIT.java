package dev.guard4j.spring.autoconfigure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.json.JsonMapper;

import static dev.guard4j.spring.autoconfigure.WebHandlerTestApp.send;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code data} is always an object and {@code fields} always an array, on every path to the response
 * (ADR-008); a real server, so that the error dispatch to {@code /error} happens.
 */
@SpringBootTest(classes = WebHandlerTestApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EmptyValuesIT {

    @Value("${local.server.port}")
    int port;

    @ParameterizedTest(name = "{0} {1}: {2}")
    @CsvSource({
        "GET,  /guard4j,               404, Guard4jException in a controller",
        "GET,  /unhandled,             500, any other exception in a controller",
        "GET,  /missing,               404, exception with a status of its own",
        "POST, /guard4j,               405, Spring MVC exception",
        "GET,  /invalid-object,        500, violation that is no input",
        "GET,  /filter/invalid-object, 500, exception on /error",
        "GET,  /status/418,            418, status on /error without exception",
        "GET,  /nowhere,               404, missing route"
    })
    void emptyValuesAreAnObjectAndAnArray(String method, String path, int status, String what) throws Exception {
        var response = send(port, method, path);
        assertThat(response.statusCode()).isEqualTo(status);
        var body = JsonMapper.builder().build().readTree(response.body());
        assertThat(body.get("data").isObject()).as("data").isTrue();
        assertThat(body.get("data").isEmpty()).as("data empty").isTrue();
        assertThat(body.get("fields").isArray()).as("fields").isTrue();
        assertThat(body.get("fields").isEmpty()).as("fields empty").isTrue();
    }

    @Test
    void validationHasFieldsAndAnEmptyObject() throws Exception {
        var response = send(port, "GET", "/page?page=0");
        assertThat(response.statusCode()).isEqualTo(422);
        var body = JsonMapper.builder().build().readTree(response.body());
        assertThat(body.get("data").isObject() && body.get("data").isEmpty()).isTrue();
        assertThat(body.get("fields").get(0).get("path").asString()).isEqualTo("page");
    }
}
