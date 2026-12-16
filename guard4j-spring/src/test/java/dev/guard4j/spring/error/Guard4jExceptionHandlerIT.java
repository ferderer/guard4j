package dev.guard4j.spring.error;

import dev.guard4j.CoreError;
import dev.guard4j.Guard4jError;
import dev.guard4j.error.Guard4jException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
                // ADR-008: the error is an object with all its dimensions
                .andExpect(jsonPath("$.error.name").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.code").value("resource-not-found"))
                .andExpect(jsonPath("$.error.message").value("Resource not found"))
                .andExpect(jsonPath("$.error.httpStatus").value(404))
                .andExpect(jsonPath("$.error.category").value("BUSINESS"))
                .andExpect(jsonPath("$.error.severity").value("INFO"))
                .andExpect(jsonPath("$.error.retryable").value(false))
                // ADR-008: no message/path in the response body
                .andExpect(jsonPath("$.message").doesNotExist())
                .andExpect(jsonPath("$.path").doesNotExist())
                .andExpect(jsonPath("$.data.resource").value("test-item"))
                .andExpect(jsonPath("$.data.id").value("123"));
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
                // the error's context is not exposed
                .andExpect(jsonPath("$.data.secret").doesNotExist());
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
                    .with("resource", "test-item")
                    .with("id", "123");
        }

        @GetMapping("/test/non-web-error")
        public String nonWebError() {
            throw new Guard4jException(PlainError.BATCH_FAILED).with("secret", "internal");
        }

        @GetMapping("/test/generic-exception")
        public String genericException() {
            throw new RuntimeException("Something went wrong");
        }
    }
}
