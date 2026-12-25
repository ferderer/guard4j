package dev.guard4j.spring.internal.error;

import dev.guard4j.CoreError;
import dev.guard4j.spring.api.ErrorResolver;
import jakarta.servlet.RequestDispatcher;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.validation.annotation.Validated;
import org.springframework.validation.beanvalidation.MethodValidationInterceptor;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

/** The answer to a failed validation does not depend on the way it reached Guard4j (ADR-007). */
@ExtendWith(OutputCaptureExtension.class)
class ValidationEntryPointsTest {

    record Signup(@NotBlank String email) {}

    @RestController
    static class Endpoints {
        @PostMapping("/body")
        void body(@Valid @RequestBody Signup signup) {}

        @GetMapping("/parameter")
        void parameter(@RequestParam @NotBlank String name) {}

        @GetMapping("/result")
        @NotBlank String result() {
            return "";
        }
    }

    @Validated
    static class Service {
        @NotBlank
        public String save(@NotBlank String name) {
            return "";
        }
    }

    /** The exceptions as Spring and Bean Validation throw them, and what the client gets. */
    enum Failure {
        BODY(422, "VALIDATION_FAILED", "NotBlank email") {
            @Override
            Exception exception() throws Exception {
                return resolved(post("/body").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\" \"}"),
                    MethodArgumentNotValidException.class);
            }
        },
        PARAMETER(422, "VALIDATION_FAILED", "NotBlank name") {
            @Override
            Exception exception() throws Exception {
                return resolved(get("/parameter?name="), HandlerMethodValidationException.class);
            }
        },
        RETURN_VALUE(500, "INTERNAL_ERROR", null) {
            @Override
            Exception exception() throws Exception {
                return resolved(get("/result"), HandlerMethodValidationException.class);
            }
        },
        VIOLATION_WITH_PARAMETER(422, "VALIDATION_FAILED", "NotBlank name") {
            @Override
            Exception exception() {
                return violation("");
            }
        },
        VIOLATION_WITHOUT_PARAMETER(500, "INTERNAL_ERROR", null) {
            @Override
            Exception exception() {
                return violation("jane");
            }
        };

        final int status;
        final String error;
        final String field;

        Failure(int status, String error, String field) {
            this.status = status;
            this.error = error;
            this.field = field;
        }

        abstract Exception exception() throws Exception;

        private static Exception resolved(RequestBuilder request, Class<? extends Exception> type) throws Exception {
            var exception = standaloneSetup(new Endpoints()).build().perform(request).andReturn().getResolvedException();
            assertThat(exception).isInstanceOf(type);
            return exception;
        }

        private static Exception violation(String name) {
            var factory = new ProxyFactory(new Service());
            factory.setProxyTargetClass(true);
            factory.addAdvice(new MethodValidationInterceptor());
            var service = (Service) factory.getProxy();
            return catchThrowableOfType(ConstraintViolationException.class, () -> service.save(name));
        }
    }

    @RestController
    record Throwing(Exception exception) {
        @GetMapping("/throw")
        void fail() throws Exception {
            throw exception;
        }
    }

    private record Answer(int status, JsonNode body) {}

    /** The answer of every entry point: both sets of advices and the {@code /error} controller. */
    private static Map<String, Answer> answers(Exception exception, ErrorResolver resolver, boolean debug) throws Exception {
        var handling = new Guard4jErrorHandling(resolver, new LevelCategoryErrorLogger(Map.of()), error -> {},
            new DebugInfo(debug, false));
        var constraints = new Guard4jConstraintViolationHandler(handling, -100);
        var answers = new LinkedHashMap<String, Answer>();
        answers.put("catch-all", answer(standaloneSetup(new Throwing(exception))
            .setControllerAdvice(constraints, new Guard4jCatchAllExceptionHandler(handling, -100)).build(), get("/throw")));
        answers.put("without catch-all", answer(standaloneSetup(new Throwing(exception))
            .setControllerAdvice(constraints, new Guard4jExceptionHandler(handling, -100)).build(), get("/throw")));
        answers.put("/error", answer(standaloneSetup(new Guard4jErrorController(handling)).build(),
            get("/error").requestAttr(RequestDispatcher.ERROR_EXCEPTION, exception)
                .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 500)));
        return answers;
    }

    private static Answer answer(MockMvc mvc, RequestBuilder request) throws Exception {
        var response = mvc.perform(request).andReturn().getResponse();
        var body = (ObjectNode) JsonMapper.builder().build().readTree(response.getContentAsString());
        body.remove("timestamp");
        return new Answer(response.getStatus(), body);
    }

    @ParameterizedTest
    @EnumSource
    void everyEntryPointGivesTheSameAnswer(Failure failure) throws Exception {
        var answers = answers(failure.exception(), new SpringErrorResolver(), false);

        assertThat(answers.values()).containsOnly(answers.get("/error"));
        var answer = answers.get("/error");
        assertThat(answer.status()).isEqualTo(failure.status);
        assertThat(answer.body().get("status").asInt()).isEqualTo(failure.status);
        assertThat(answer.body().get("error").get("name").asString()).isEqualTo(failure.error);
        assertThat(answer.body().get("data").isEmpty()).isTrue();
        assertThat(answer.body().get("fields").valueStream()
            .map(field -> field.get("code").asString() + " " + field.get("path").asString()))
            .isEqualTo(failure.field == null ? List.of() : List.of(failure.field));
    }

    @ParameterizedTest
    @EnumSource
    void theResolverOfTheApplicationDecidesOnEveryPath(Failure failure) throws Exception {
        var exception = failure.exception();
        var fields = answers(exception, new SpringErrorResolver(), false).get("/error").body().get("fields");

        assertThat(answers(exception, ex -> CoreError.RESOURCE_CONFLICT, false)).allSatisfy((entryPoint, answer) -> {
            assertThat(answer.status()).isEqualTo(409);
            assertThat(answer.body().get("error").get("name").asString()).isEqualTo("RESOURCE_CONFLICT");
            assertThat(answer.body().get("fields")).isEqualTo(fields);
        });
    }

    /** The message of Spring's exception for a request body contains the rejected value. */
    @ParameterizedTest
    @EnumSource
    void debugInfoIsTheSameOnEveryPathAndNotGivenForInput(Failure failure) throws Exception {
        var answers = answers(failure.exception(), new SpringErrorResolver(), true);

        assertThat(answers.values()).containsOnly(answers.get("/error"));
        assertThat(answers.get("/error").body().get("data").has("debug")).isEqualTo(failure.field == null);
    }

    @Test
    void theLogLineHasTheFullPathsOnEveryPath(CapturedOutput output) throws Exception {
        answers(Failure.VIOLATION_WITH_PARAMETER.exception(), new SpringErrorResolver(), false);

        assertThat(output.getOut().lines().filter(line -> line.contains("(ConstraintViolationException) [save.name]")))
            .hasSize(3);
    }
}
