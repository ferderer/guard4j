package dev.guard4j.spring.internal.error;

import dev.guard4j.CoreError;
import dev.guard4j.Guard4jError;
import dev.guard4j.error.Guard4jException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.boot.webmvc.error.ErrorController;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for Guard4j web exception handling.
 */
@SpringBootTest(
    classes = {Guard4jExceptionHandlerIT.TestApplication.class, Guard4jExceptionHandlerIT.TestController.class}
)
@TestPropertySource(properties = {
        "guard4j.enabled=true",
        "guard4j.web.enabled=true",
        "guard4j.include-stack-trace=false"
})
@ExtendWith(OutputCaptureExtension.class)
class Guard4jExceptionHandlerIT {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .build();
    }

    /**
     * The application does not exclude ErrorMvcAutoConfiguration: the starter makes Boot's
     * BasicErrorController back off, so /error is mapped once, by Guard4j (fix 5, ADR-007).
     */
    @Test
    void shouldReplaceBootsErrorControllerWithoutApplicationExclude() throws Exception {
        assertThat(context.getBeansOfType(ErrorController.class).values())
            .singleElement().isInstanceOf(Guard4jErrorController.class);

        mockMvc.perform(get("/error").requestAttr("jakarta.servlet.error.status_code", 404))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldHandleGuard4jExceptionWithStructuredResponse() throws Exception {
        mockMvc.perform(get("/test/app-exception"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(404))
                // ADR-008: the error is an object with what a client acts on
                .andExpect(jsonPath("$.error.name").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.code").value("resource-not-found"))
                .andExpect(jsonPath("$.error.message").value("Resource not found"))
                .andExpect(jsonPath("$.error.httpStatus").doesNotExist())
                .andExpect(jsonPath("$.error.category").value("BUSINESS"))
                .andExpect(jsonPath("$.error.severity").doesNotExist())
                .andExpect(jsonPath("$.error.retryable").value(false))
                // ADR-008: no message/path in the response body
                .andExpect(jsonPath("$.message").doesNotExist())
                .andExpect(jsonPath("$.path").doesNotExist())
                .andExpect(jsonPath("$.data.resource").value("test-item"))
                .andExpect(jsonPath("$.data.id").value("123"))
                .andExpect(jsonPath("$.fields").isArray())
                .andExpect(jsonPath("$.fields").isEmpty());
    }

    @Test
    void exposedRecordsAndListsReachTheClient() throws Exception {
        mockMvc.perform(get("/test/findings"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.data.slug").value("radar-1"))
                .andExpect(jsonPath("$.data.findings[0].rule").value("TAKE_REQUIRED"))
                .andExpect(jsonPath("$.data.findings[0].line").value(7));
    }

    @Test
    void logContextGoesToTheLogLineOnly(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/test/log-context"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.data.id").value("42"))
                .andExpect(jsonPath("$.data.upstreamStatus").doesNotExist());

        assertThat(output.getOut())
            .contains("502 EXTERNAL_SERVICE_ERROR — GET /test/log-context id=42 upstreamStatus=503");
    }

    @Test
    void fieldsFillTheTopLevelFields() throws Exception {
        mockMvc.perform(get("/test/fields"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.name").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields[0].code").value("NotBlank"))
                .andExpect(jsonPath("$.fields[0].path").value("email"))
                .andExpect(jsonPath("$.fields[1].code").value("Size"))
                .andExpect(jsonPath("$.fields[1].path").value("name"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void disallowedElementFailsWhereExposeIsCalled() throws Exception {
        mockMvc.perform(get("/test/disallowed-element"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.name").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.data.causes").doesNotExist());
    }

    @Test
    void shouldHandleGenericException() throws Exception {
        mockMvc.perform(get("/test/generic-exception"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error.name").value("INTERNAL_ERROR"))
                // ADR-002: an unexpected failure is not worth a retry
                .andExpect(jsonPath("$.error.category").value("INTERNAL"))
                .andExpect(jsonPath("$.error.retryable").value(false))
                .andExpect(jsonPath("$.message").doesNotExist());
    }

    @Test
    void shouldFallBackTo500ForErrorWithoutHttpMapping() throws Exception {
        mockMvc.perform(get("/test/non-web-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.name").value("INTERNAL_ERROR"))
                // what the exception exposes is meant for a mapped error only
                .andExpect(jsonPath("$.data.secret").doesNotExist())
                .andExpect(jsonPath("$.fields").isArray())
                .andExpect(jsonPath("$.fields").isEmpty());
    }

    @Test
    void shouldNotExposeDebugInfoByDefault() throws Exception {
        mockMvc.perform(get("/test/generic-exception"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.data.debug").doesNotExist());
    }

    /** Implements only the core interface, no WebError. */
    enum PlainError implements Guard4jError {
        BATCH_FAILED;

        @Override
        public String message() {
            return "Batch failed";
        }
    }

    record Finding(String rule, int line) {}

    /**
     * No component scan: a scan of this package would also register the library's own
     * handler classes as beans, which a real application never does.
     */
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class TestApplication {
        // Guard4j auto-configuration will be applied automatically
    }

    @RestController
    static class TestController {

        @GetMapping("/test/app-exception")
        public String appException() {
            throw new Guard4jException(CoreError.RESOURCE_NOT_FOUND)
                    .expose("resource", "test-item")
                    .expose("id", "123");
        }

        @GetMapping("/test/findings")
        public String findings() {
            throw new Guard4jException(CoreError.BUSINESS_RULE_VIOLATION)
                    .expose("slug", "radar-1")
                    .expose("findings", List.of(new Finding("TAKE_REQUIRED", 7)));
        }

        @GetMapping("/test/log-context")
        public String logContext() {
            throw new Guard4jException(CoreError.EXTERNAL_SERVICE_ERROR)
                    .expose("id", "42")
                    .log("upstreamStatus", 503);
        }

        @GetMapping("/test/fields")
        public String fields() {
            throw new Guard4jException(CoreError.VALIDATION_FAILED)
                    .field("NotBlank", "email")
                    .field("Size", "name");
        }

        @GetMapping("/test/disallowed-element")
        public String disallowedElement() {
            throw new Guard4jException(CoreError.BUSINESS_RULE_VIOLATION)
                    .expose("causes", List.of(new IllegalStateException("s3cret")));
        }

        @GetMapping("/test/non-web-error")
        public String nonWebError() {
            throw new Guard4jException(PlainError.BATCH_FAILED)
                    .expose("secret", "internal")
                    .field("NotBlank", "secret");
        }

        @GetMapping("/test/generic-exception")
        public String genericException() {
            throw new RuntimeException("Something went wrong");
        }
    }
}
