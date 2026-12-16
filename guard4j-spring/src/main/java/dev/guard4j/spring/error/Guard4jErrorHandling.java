package dev.guard4j.spring.error;

import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;
import dev.guard4j.spring.api.*;
import dev.guard4j.spring.observability.ContextMdcFilter;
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
 * Shared error handling logic for {@link Guard4jExceptionHandler}
 * and {@link Guard4jErrorController}.
 *
 * <p>Both subclasses exhibit identical behaviour — only their entry points differ:
 * <ul>
 *   <li>{@link Guard4jExceptionHandler} — catches exceptions from the DispatcherServlet layer</li>
 *   <li>{@link Guard4jErrorController}  — handles ErrorPage redirects (Filter-level exceptions,
 *       direct HTTP errors)</li>
 * </ul>
 */
abstract class Guard4jErrorHandling {

    private static final Logger log = LoggerFactory.getLogger(Guard4jErrorHandling.class);

    protected final ErrorResolver       resolver;
    protected final ErrorLogger         logger;
    protected final ErrorMetrics        metrics;
    protected final ErrorSerializer     serializer;
    protected final DebugInfo           debugInfo;
    private volatile RequestMappingHandlerAdapter adapter;

    protected Guard4jErrorHandling(ErrorResolver resolver,
                                   ErrorLogger logger,
                                   ErrorMetrics metrics,
                                   ErrorSerializer serializer,
                                   DebugInfo debugInfo) {
        this.resolver  = resolver;
        this.logger    = logger;
        this.metrics   = metrics;
        this.serializer = serializer;
        this.debugInfo = debugInfo;
    }

    // ─── Shared entry points ──────────────────────────────────────────────────

    /**
     * The error comes from the {@link Guard4jException} or from the {@link ErrorResolver}.
     * If it has no HTTP mapping (it is not a {@link WebError}), the response is a generic 500
     * without the exception's data, so internal context is not exposed (ADR-001). The
     * original exception is still passed on as the cause for logging. {@link DebugInfo}
     * adds exception details to {@code data} if enabled.
     */
    protected ResponseEntity<ErrorResponse> processException(Throwable ex, HttpServletRequest request) {
        var error = ex instanceof Guard4jException g ? g.error() : resolver.resolve(ex);
        if (!(error instanceof WebError web)) {
            return process(CoreError.INTERNAL_ERROR, ex, request, debugInfo.addTo(Map.of(), ex));
        }
        var data = ex instanceof Guard4jException g ? g.data() : Map.<String, Object>of();
        return process(web, ex, request, debugInfo.addTo(data, ex));
    }

    protected ResponseEntity<ErrorResponse> processValidation(
            WebError error,
            Throwable ex,
            List<ErrorResponse.FieldError> fields,
            HttpServletRequest request) {
        report(error, ex, request);
        return response(error, request).body(serializer.serializeValidation(error, fields));
    }

    protected ResponseEntity<ErrorResponse> process(WebError error,
                                                     Throwable cause,
                                                     HttpServletRequest request,
                                                     Map<String, Object> data) {
        report(error, cause, request);
        var response = response(error, request);
        if (cause instanceof org.springframework.web.ErrorResponse spring) {
            response.headers(spring.getHeaders());   // e.g. Allow for 405, Accept for 415
        }
        return response.body(serializer.serialize(error, data));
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
