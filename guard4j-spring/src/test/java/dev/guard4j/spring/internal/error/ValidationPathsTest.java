package dev.guard4j.spring.internal.error;

import dev.guard4j.error.FieldError;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.annotation.Validated;
import org.springframework.validation.beanvalidation.MethodValidationInterceptor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

/**
 * The path of a field names the value as the client sent it, also inside lists, maps and sets: the nodes
 * of container elements ({@code <list element>}, {@code <map value>}, …) do not appear. The same on every
 * way into validation.
 */
class ValidationPathsTest {

    record Candidate(@NotBlank String url) {}

    record Batch(List<@NotBlank String> urls, List<@Valid Candidate> candidates,
                 Map<String, @NotBlank String> aiParts, Set<@NotBlank String> tags) {}

    static final List<FieldError> BATCH_FIELDS = List.of(
        new FieldError("NotBlank", "urls[1]"),
        new FieldError("NotBlank", "candidates[2].url"),
        new FieldError("NotBlank", "aiParts[key]"),
        new FieldError("NotBlank", "tags[]"));

    static final String BATCH_JSON = """
        {"urls":["a",""],"candidates":[{"url":"x"},{"url":"y"},{"url":""}],"aiParts":{"key":""},"tags":[""]}""";

    @RestController
    static class Endpoints {
        @PostMapping("/body")
        void body(@Valid @RequestBody Batch batch) {}

        @PostMapping("/body-and-parameter")
        void bodyAndParameter(@Valid @RequestBody Batch batch, @RequestParam(required = false) @NotBlank String q) {}

        @PostMapping("/parameter")
        void parameter(@RequestParam List<@NotBlank String> urls) {}

        @PostMapping("/list")
        void list(@RequestBody List<@Valid Candidate> candidates) {}
    }

    @Validated
    public static class Service {
        public void save(@Valid Batch batch) {}

        public void urls(List<@NotBlank String> urls) {}

        public void name(@NotBlank String name) {}
    }

    private final Guard4jErrorHandling handling = new Guard4jErrorHandling(new SpringErrorResolver(),
        new LevelCategoryErrorLogger(Map.of()), error -> {}, new DebugInfo(false, false));

    private final MockMvc mvc = standaloneSetup(new Endpoints())
        .setControllerAdvice(new Guard4jExceptionHandler(handling, -100))
        .build();

    @Test
    void validBodyPathsStartAtTheBody() throws Exception {
        expectBatchFields("/body");
    }

    @Test
    void methodValidationKeepsTheBodyPaths() throws Exception {
        expectBatchFields("/body-and-parameter?q=x");
    }

    @Test
    void elementOfAParameterHasItsIndex() throws Exception {
        mvc.perform(post("/parameter?urls=a&urls="))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.fields.length()").value(1))
            .andExpect(jsonPath("$.fields[0].path").value("urls[1]"));
    }

    @Test
    void elementOfAListBodyStartsWithItsIndex() throws Exception {
        mvc.perform(post("/list").contentType(MediaType.APPLICATION_JSON).content("[{\"url\":\"x\"},{\"url\":\"\"}]"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.fields.length()").value(1))
            .andExpect(jsonPath("$.fields[0].path").value("[1].url"));
    }

    @Test
    void validatedParameterPathsStartAtTheParameter() {
        var proxy = proxy();
        assertThat(fields(() -> proxy.save(new Batch(List.of("a", ""),
                List.of(new Candidate("x"), new Candidate("y"), new Candidate("")), Map.of("key", ""), Set.of("")))))
            .containsExactlyInAnyOrderElementsOf(BATCH_FIELDS);
        assertThat(fields(() -> proxy.urls(List.of("a", "")))).containsExactly(new FieldError("NotBlank", "urls[1]"));
        assertThat(fields(() -> proxy.name(" "))).containsExactly(new FieldError("NotBlank", "name"));
    }

    private void expectBatchFields(String path) throws Exception {
        var result = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(BATCH_JSON))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.fields.length()").value(BATCH_FIELDS.size()));
        for (var field : BATCH_FIELDS) {
            result.andExpect(jsonPath("$.fields[?(@.path=='" + field.path() + "')].code").value(field.code()));
        }
    }

    private Service proxy() {
        var factory = new ProxyFactory(new Service());
        factory.addAdvice(new MethodValidationInterceptor());
        return (Service) factory.getProxy();
    }

    private List<FieldError> fields(Runnable call) {
        var violation = assertThrows(ConstraintViolationException.class, call::run);
        var response = new Guard4jConstraintViolationHandler(handling, -100)
            .handle(violation, violation, new MockHttpServletRequest());
        assertThat(response.getStatusCode().value()).isEqualTo(422);
        return response.getBody().fields();
    }
}
