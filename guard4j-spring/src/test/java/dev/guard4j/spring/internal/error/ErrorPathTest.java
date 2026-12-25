package dev.guard4j.spring.internal.error;

import java.util.Map;
import dev.guard4j.spring.api.ErrorResponse;
import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

/** The response survives hostile clients and broken collaborators. */
@ExtendWith(OutputCaptureExtension.class)
class ErrorPathTest {

    @RestController
    static class Endpoints {
        @GetMapping("/denied-with-own-error")
        void deniedWithOwnError() {
            throw new Guard4jException(CoreError.RESOURCE_GONE, new AccessDeniedException("no"));
        }

        @GetMapping("/invalid-with-own-error")
        void invalidWithOwnError() {
            throw new Guard4jException(CoreError.RESOURCE_CONFLICT, new jakarta.validation.ConstraintViolationException(Set.of()));
        }

        @GetMapping("/missing")
        void missing() {
            throw new Guard4jException(CoreError.RESOURCE_NOT_FOUND);
        }
    }

    /** What an application registers to answer browsers with its own page. */
    static class HtmlErrorPage extends AbstractHttpMessageConverter<ErrorResponse> {
        HtmlErrorPage() {
            super(MediaType.TEXT_HTML);
        }

        @Override
        protected boolean supports(Class<?> type) {
            return ErrorResponse.class.equals(type);
        }

        @Override
        protected ErrorResponse readInternal(Class<? extends ErrorResponse> type, HttpInputMessage input) {
            throw new UnsupportedOperationException();
        }

        @Override
        protected void writeInternal(ErrorResponse error, HttpOutputMessage output) throws IOException {
            output.getBody().write(("<h1>" + error.status() + "</h1>").getBytes(StandardCharsets.UTF_8));
        }
    }

    private final Guard4jCatchAllExceptionHandler handler = new Guard4jCatchAllExceptionHandler(new Guard4jErrorHandling(new SpringErrorResolver(),
        new LevelCategoryErrorLogger(Map.of()),
        error -> { throw new IllegalStateException("metrics down"); }, new DebugInfo(false, false)), -100);

    private final MockMvc mvc = standaloneSetup(new Endpoints()).setControllerAdvice(handler).build();

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void failingSpiBeansDoNotReplaceTheResponse() throws Exception {
        mvc.perform(get("/missing"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error.name").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void aClientThatAcceptsOnlyTextStillGetsTheStatus() throws Exception {
        mvc.perform(get("/missing").accept(MediaType.TEXT_PLAIN))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error.name").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void anApplicationsConverterRendersTheErrorForBrowsers() throws Exception {
        var browser = standaloneSetup(new Endpoints()).setControllerAdvice(handler)
            .setMessageConverters(new HtmlErrorPage(), new JacksonJsonHttpMessageConverter())
            .build();

        browser.perform(get("/missing").accept(MediaType.TEXT_HTML))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
            .andExpect(content().string("<h1>404</h1>"));
        browser.perform(post("/missing").accept(MediaType.TEXT_HTML))   // a Spring MVC exception
            .andExpect(status().isMethodNotAllowed())
            .andExpect(content().string("<h1>405</h1>"));
        browser.perform(get("/missing").accept(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.error.name").value("RESOURCE_NOT_FOUND"));
        browser.perform(get("/missing").accept(MediaType.IMAGE_PNG))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error.name").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void askingForTheErrorPageItselfIs404() {
        var controller = new Guard4jErrorController(new Guard4jErrorHandling(new SpringErrorResolver(), new LevelCategoryErrorLogger(Map.of()),
            error -> {}, new DebugInfo(false, false)));

        var response = controller.handle(new MockHttpServletRequest("GET", "/error"));

        assertThat(response.getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void theErrorDispatchLogsTheFailedPath(CapturedOutput output) {
        var request = new MockHttpServletRequest("GET", "/error");
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/orders/7");

        new LevelCategoryErrorLogger(Map.of()).log(CoreError.INTERNAL_ERROR, new RuntimeException(), request);

        assertThat(output).contains("GET /orders/7");
    }

    /** E.g. a security filter that hands its exception on inside the application's own error. */
    @Test
    void anErrorNamedByTheApplicationWinsOverItsCause() throws Exception {
        var advices = standaloneSetup(new Endpoints())
            .setControllerAdvice(handler, accessDeniedAdvice(), new Guard4jConstraintViolationHandler(new Guard4jErrorHandling(new SpringErrorResolver(), new LevelCategoryErrorLogger(Map.of()), error -> {},
                new DebugInfo(false, false)), -100))
            .build();

        advices.perform(get("/denied-with-own-error"))
            .andExpect(jsonPath("$.error.name").value("RESOURCE_GONE"));
        advices.perform(get("/invalid-with-own-error"))
            .andExpect(jsonPath("$.error.name").value("RESOURCE_CONFLICT"));
    }

    @Test
    void anonymousAccessDeniedIsLeftToSpringSecurity() {
        var denied = new AccessDeniedException("no");
        var advice = accessDeniedAdvice();
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
            "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        assertThatThrownBy(() -> advice.handle(denied, denied, new MockHttpServletRequest())).isSameAs(denied);
    }

    @Test
    void authenticatedAccessDeniedIs403() {
        SecurityContextHolder.getContext().setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated("jane", "n/a", List.of()));

        var denied = new AccessDeniedException("no");
        var response = accessDeniedAdvice().handle(denied, denied, new MockHttpServletRequest());

        assertThat(response.getStatusCode().value()).isEqualTo(403);
        assertThat(response.getBody().error()).containsEntry("name", "ACCESS_DENIED");
    }

    private static Guard4jAccessDeniedHandler accessDeniedAdvice() {
        return new Guard4jAccessDeniedHandler(new Guard4jErrorHandling(new SpringErrorResolver(), new LevelCategoryErrorLogger(Map.of()),
            error -> {}, new DebugInfo(false, false)), -100);
    }

    @Test
    void theMessageConvertersAreLookedUpWithTheFirstErrorOnly() {
        var context = mock(WebApplicationContext.class);
        ObjectProvider<RequestMappingHandlerAdapter> adapters = mock();
        when(context.getBeanProvider(RequestMappingHandlerAdapter.class)).thenReturn(adapters);
        when(adapters.getIfUnique()).thenReturn(new RequestMappingHandlerAdapter());
        var controller = new Guard4jErrorController(new Guard4jErrorHandling(new SpringErrorResolver(), (error, cause, request) -> {},
            error -> {}, new DebugInfo(false, false)));
        var request = new MockHttpServletRequest("GET", "/error");
        request.setAttribute(DispatcherServlet.WEB_APPLICATION_CONTEXT_ATTRIBUTE, context);

        controller.handle(request);
        controller.handle(request);

        verify(context).getBeanProvider(RequestMappingHandlerAdapter.class);
    }
}
