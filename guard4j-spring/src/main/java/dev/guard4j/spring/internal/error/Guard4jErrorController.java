package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.api.ErrorResponse;
import dev.guard4j.spring.error.SpringError;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.DispatcherServlet;

import java.util.List;
import java.util.Map;

/**
 * Handles ErrorPage redirects — catches Filter-level exceptions and
 * direct HTTP errors (e.g. 404 from no matching route) that
 * {@link Guard4jExceptionHandler} cannot intercept.
 *
 * <p>An entry point only: it finds the exception or the status and hands it to {@link Guard4jErrorHandling}.
 *
 * <p>Registered via {@code ErrorPageRegistrar} in
 * {@link dev.guard4j.spring.autoconfigure.Guard4jWebAutoConfiguration}:
 * <pre>{@code
 * registry.addErrorPages(new ErrorPage("/error"));
 * }</pre>
 *
 * <p>It implements Boot's {@link ErrorController}, and the auto-configuration runs before
 * {@code ErrorMvcAutoConfiguration}, so Boot's {@code BasicErrorController} backs off and
 * {@code /error} is mapped only once. The application needs no exclude (ADR-007).
 */
@RestController
public class Guard4jErrorController implements ErrorController {

    private final Guard4jErrorHandling handling;

    public Guard4jErrorController(Guard4jErrorHandling handling) {
        this.handling = handling;
    }

    // Every method: the container forwards the failed request to /error with its own method, and a GET-only
    // mapping would answer a failed POST with 405. The endpoint only renders an error and changes no state.
    @SuppressWarnings("java:S3752")
    @RequestMapping("/error")
    ResponseEntity<ErrorResponse> handle(HttpServletRequest request) {
        var status = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        var ex     = exception(request);

        if (ex != null) {
            return handling.processException(ex, request);
        }

        // No exception — direct HTTP error (e.g. 404 from Filter, 403 from Security).
        // No status either: a client asked for /error itself, which is not a server failure.
        var error = status == null ? SpringError.ENDPOINT_NOT_FOUND : SpringErrorResolver.forStatus(status);
        return handling.process(error, null, request, Map.of(), List.of());
    }

    /**
     * The exception that led here: thrown up to the container, or resolved by a Spring
     * {@code HandlerExceptionResolver} that then called {@code sendError} (e.g. 405 from
     * {@code DefaultHandlerExceptionResolver} with {@code guard4j.web.handle-spring-exceptions=false}).
     */
    private static Throwable exception(HttpServletRequest request) {
        if (request.getAttribute(RequestDispatcher.ERROR_EXCEPTION) instanceof Throwable thrown) {
            return unwrap(thrown);
        }
        return request.getAttribute(DispatcherServlet.EXCEPTION_ATTRIBUTE) instanceof Throwable resolved ? resolved : null;
    }

    /** DispatcherServlet wraps an unhandled exception in a plain ServletException ("Request processing failed"). */
    private static Throwable unwrap(Throwable ex) {
        while (ex.getClass() == ServletException.class && ex.getCause() != null) {
            ex = ex.getCause();
        }
        return ex;
    }
}
