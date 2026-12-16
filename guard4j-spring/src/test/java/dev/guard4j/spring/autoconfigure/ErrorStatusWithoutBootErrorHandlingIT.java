package dev.guard4j.spring.autoconfigure;

import org.springframework.boot.test.context.SpringBootTest;

/** The recommended setup (ADR-007): the error page works without Boot's error handling. */
@SpringBootTest(classes = WebHandlerTestApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.autoconfigure.exclude=org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration")
class ErrorStatusWithoutBootErrorHandlingIT extends ErrorStatusIT {
}
