package dev.guard4j.spring.internal.error;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * {@code guard4j.include-debug-info} and {@code guard4j.include-stack-trace} add the exception
 * to {@code data.debug} (fix 9). Meant for development only; both default to false.
 */
@SpringBootTest(
    classes = {Guard4jExceptionHandlerIT.TestApplication.class, Guard4jExceptionHandlerIT.TestController.class}
)
@TestPropertySource(properties = {
        "guard4j.include-debug-info=true",
        "guard4j.include-stack-trace=true"
})
class DebugInfoIT {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void addsExceptionAndStackTraceToData() throws Exception {
        mockMvc.perform(get("/test/generic-exception"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.data.debug.exception").value("java.lang.RuntimeException"))
                .andExpect(jsonPath("$.data.debug.message").value("Something went wrong"))
                .andExpect(jsonPath("$.data.debug.stackTrace[0]").value("java.lang.RuntimeException: Something went wrong"))
                .andExpect(jsonPath("$.data.debug.stackTrace", hasItem(startsWith("at dev.guard4j.spring.internal.error.Guard4jExceptionHandlerIT$TestController.genericException"))));
    }

    @Test
    void keepsTheExceptionDataNextToTheDebugInfo() throws Exception {
        mockMvc.perform(get("/test/app-exception"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.data.resource").value("test-item"))
                .andExpect(jsonPath("$.data.debug.exception").value("dev.guard4j.error.Guard4jException"));
    }
}
