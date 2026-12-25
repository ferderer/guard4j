package dev.guard4j.spring.internal.error;

import java.util.Map;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

/** What the client learns from a failed validation, through Spring MVC's own validation paths. */
class ValidationFieldsTest {

    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @Constraint(validatedBy = SameValidator.class)
    @interface Same {
        String message() default "differ";
        Class<?>[] groups() default {};
        Class<? extends Payload>[] payload() default {};
    }

    public static class SameValidator implements ConstraintValidator<Same, Form> {
        @Override
        public boolean isValid(Form form, ConstraintValidatorContext context) {
            return form.a().equals(form.b());
        }
    }

    @Same
    record Form(String a, String b) {}

    record Item(String name, String internal) {}

    record Order(@Size(max = 1) List<Item> items) {}

    @RestController
    static class Endpoints {
        @PostMapping("/form")
        void form(@Valid @RequestBody Form form) {}

        @PostMapping("/order")
        void order(@Valid @RequestBody Order order, @RequestParam(defaultValue = "1") @Min(1) int page) {}
    }

    private final MockMvc mvc = standaloneSetup(new Endpoints())
        .setControllerAdvice(new Guard4jExceptionHandler(new Guard4jErrorHandling(new SpringErrorResolver(), new LevelCategoryErrorLogger(Map.of()),
            error -> {}, new DebugInfo(false, false)), -100))
        .build();

    @Test
    void classLevelConstraintsAreReported() throws Exception {
        mvc.perform(post("/form").contentType(MediaType.APPLICATION_JSON).content("{\"a\":\"x\",\"b\":\"y\"}"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.fields[0].code").value("Same"))
            .andExpect(jsonPath("$.fields[0].path").value(""));
    }

    @Test
    void methodValidationIs422WithParameterAndBodyFields() throws Exception {
        mvc.perform(post("/order?page=0").contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[{\"name\":\"a\",\"internal\":\"x\"},{\"name\":\"b\",\"internal\":\"y\"}]}"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.error.name").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.fields[?(@.path=='page')].code").value("Min"))
            .andExpect(jsonPath("$.fields[?(@.path=='items')].code").value("Size"));
    }

    @Test
    void rejectedValuesAreNotEchoed() throws Exception {
        mvc.perform(post("/order").contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[{\"name\":\"a\",\"internal\":\"s3cret\"},{\"name\":\"b\",\"internal\":\"y\"}]}"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.fields[0].path").value("items"))
            .andExpect(jsonPath("$.fields[0].value").doesNotExist())
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("s3cret"))));
    }
}
