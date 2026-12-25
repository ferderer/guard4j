package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.api.ErrorLogger;
import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.spring.api.ErrorResolver;
import dev.guard4j.spring.api.ErrorResponse;
import dev.guard4j.CoreError;
import dev.guard4j.error.FieldError;
import dev.guard4j.error.Guard4jException;
import dev.guard4j.spring.internal.observability.ContextMdcFilter;
import dev.guard4j.error.WebError;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.util.List;
import java.util.Map;

/**
 * The one error path (ADR-007): resolve the error, log and count it, build the response. The exception
 * handlers and the {@code /error} controller are only its entry points and delegate to this bean.
 */
public class Guard4jErrorHandling {

    private static final Logger log = LoggerFactory.getLogger(Guard4jErrorHandling.class);

    private final ErrorResolver resolver;
    private final ErrorLogger logger;
    private final ErrorMetrics metrics;
    private final DebugInfo debugInfo;
    private volatile RequestMappingHandlerAdapter adapter;

    public Guard4jErrorHandling(ErrorResolver resolver,
                                ErrorLogger logger,
                                ErrorMetrics metrics,
                                DebugInfo debugInfo) {
        this.resolver = resolver;
        this.logger = logger;
        this.metrics = metrics;
        this.debugInfo = debugInfo;
    }

    /**
     * The error comes from the {@link Guard4jException} or from the {@link ErrorResolver}.
     * {@code data} is what the exception exposes, {@code fields} its validation errors: those the application
     * put into a {@link Guard4jException}, or the invalid input of a validation exception
     * ({@link ValidationErrors}), whichever error the resolver gives it. If the error has
     * no HTTP mapping (it is not a {@link WebError}), the response is a generic 500 with both empty, so
     * nothing meant for a mapped error reaches the client (ADR-001). The original exception is still
     * passed on as the cause for logging. {@link DebugInfo} adds exception details to {@code data} if
     * enabled.
     */
    ResponseEntity<ErrorResponse> processException(Throwable ex, HttpServletRequest request) {
        var error = ex instanceof Guard4jException g ? g.error() : resolver.resolve(ex);
        if (!(error instanceof WebError web)) {
            return process(CoreError.INTERNAL_ERROR, ex, request, debugInfo.addTo(Map.of(), ex), List.of());
        }
        if (ex instanceof Guard4jException g) {
            return process(web, ex, request, debugInfo.addTo(g.exposed(), ex), g.fields());
        }
        var fields = ValidationErrors.fields(ex);
        return process(web, ex, request, fields.isEmpty() ? debugInfo.addTo(Map.of(), ex) : Map.of(), fields);
    }

    ResponseEntity<ErrorResponse> process(WebError error,
                                          Throwable cause,
                                          HttpServletRequest request,
                                          Map<String, Object> data,
                                          List<FieldError> fields) {
        report(error, cause, request);
        var response = response(error, request);
        if (cause instanceof org.springframework.web.ErrorResponse spring) {
            response.headers(spring.getHeaders());   // e.g. Allow for 405, Accept for 415
        }
        return response.body(new ErrorResponse(System.currentTimeMillis(), error.httpStatus().value(),
            ErrorDimensions.of(error), data, fields));
    }

    /**
     * Content negotiation decides as long as a message converter can meet the Accept header, so an
     * application can render {@link ErrorResponse} as HTML or XML. Otherwise JSON: the client would
     * get 406 instead of the error's status.
     */
    private ResponseEntity.BodyBuilder response(WebError error, HttpServletRequest request) {
        var response = ResponseEntity.status(error.httpStatus().value());
        return negotiable(request) ? response : response.contentType(MediaType.APPLICATION_JSON);
    }

    private boolean negotiable(HttpServletRequest request) {
        var adapter = adapter(request);
        if (adapter == null) {
            return false;
        }
        try {
            var accepted = new ServletServerHttpRequest(request).getHeaders().getAccept();
            return (accepted.isEmpty() ? List.of(MediaType.ALL) : accepted).stream()
                .anyMatch(type -> adapter.getMessageConverters().stream()
                    .anyMatch(converter -> converter.canWrite(ErrorResponse.class, type)));
        } catch (InvalidMediaTypeException e) {
            return false;
        }
    }

    /** Looked up with the first error, when the web context is complete, and kept. */
    private RequestMappingHandlerAdapter adapter(HttpServletRequest request) {
        var found = adapter;
        if (found == null) {
            var context = RequestContextUtils.findWebApplicationContext(request);
            if (context != null) {
                found = context.getBeanProvider(RequestMappingHandlerAdapter.class).getIfUnique();
                adapter = found;
            }
        }
        return found;
    }

    /** One log line and one count per error. A failing bean must not replace the error response. */
    private void report(WebError error, Throwable cause, HttpServletRequest request) {
        ContextMdcFilter.runWithContext(request,
            () -> safely("ErrorLogger", error, () -> logger.log(error, cause, request)));
        safely("ErrorMetrics", error, () -> metrics.record(error));
    }

    private static void safely(String what, WebError error, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.warn("{} failed for {}", what, error.name(), e);
        }
    }
}
