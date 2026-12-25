package dev.guard4j.spring.autoconfigure;

import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Application for the guard4j.web.* tests: an application advice next to Guard4j's handler.
 * No component scan, so the beans do not leak into other tests.
 */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@Import({WebHandlerTestApp.Endpoints.class, WebHandlerTestApp.ApplicationAdvice.class, WebHandlerTestApp.StatusFilter.class})
class WebHandlerTestApp {

    @RestController
    static class Endpoints {

        @GetMapping("/illegal-state")
        String illegalState() {
            throw new IllegalStateException("handled by the application");
        }

        @GetMapping("/guard4j")
        String guard4j() {
            throw new Guard4jException(CoreError.RESOURCE_NOT_FOUND);
        }

        @GetMapping("/gone")
        String gone() {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.GONE);
        }

        @GetMapping("/missing")
        String missing() {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }

        @GetMapping("/payment-required")
        String paymentRequired() {
            throw new PaymentRequiredException();
        }

        @GetMapping("/invalid-object")
        String invalidObject() {
            throw invalid();
        }

        @GetMapping("/page")
        String page(@org.springframework.web.bind.annotation.RequestParam
                    @jakarta.validation.constraints.Min(1) int page) {
            return "page";
        }

        @GetMapping("/unhandled")
        String unhandled() {
            throw new UnsupportedOperationException("nobody handles this");
        }
    }

    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.PAYMENT_REQUIRED)
    static class PaymentRequiredException extends RuntimeException {}

    record Article(@jakarta.validation.constraints.NotBlank String title) {}

    /** What an application throws that validates an object itself. */
    static jakarta.validation.ConstraintViolationException invalid() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            return new jakarta.validation.ConstraintViolationException(
                factory.getValidator().validate(new Article("")));
        }
    }

    /** Answers /status/{code} with sendError(code) and no exception, like a rate-limit filter. */
    static class StatusFilter extends org.springframework.web.filter.OncePerRequestFilter {

        @Override
        protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                        jakarta.servlet.http.HttpServletResponse response,
                                        jakarta.servlet.FilterChain chain) throws jakarta.servlet.ServletException, IOException {
            var path = request.getRequestURI();
            if (path.startsWith("/status/")) {
                response.sendError(Integer.parseInt(path.substring("/status/".length())));
                return;
            }
            if (path.equals("/filter/invalid-object")) {
                throw invalid();
            }
            chain.doFilter(request, response);
        }
    }

    /** The application's own handler, ordered between Guard4j's default (-100) and LOWEST_PRECEDENCE. */
    @RestControllerAdvice
    @Order(0)
    static class ApplicationAdvice {

        @ExceptionHandler(IllegalStateException.class)
        ResponseEntity<String> handle(IllegalStateException ex) {
            return ResponseEntity.status(418).body("application");
        }
    }

    static HttpResponse<String> send(int port, String method, String path) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .method(method, HttpRequest.BodyPublishers.noBody())
            .header("Accept", "application/json")
            .build();
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
