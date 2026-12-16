package dev.guard4j.spring.error;

import dev.guard4j.error.Guard4jException;
import dev.guard4j.spring.api.ErrorLogger;
import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.spring.api.ErrorResolver;
import dev.guard4j.spring.api.ErrorSerializer;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Access denied in a controller or by method security. For an anonymous user this is not 403 but
 * the start of authentication: the exception is passed on to Spring Security, whose entry point
 * answers (401, a redirect to the login page, a {@code WWW-Authenticate} header). Without this
 * advice the catch-all handler would swallow it.
 *
 * <p>Registered only with Spring Security and the catch-all handler; ordered one step before it.
 */
@RestControllerAdvice
public class Guard4jAccessDeniedHandler extends Guard4jErrorHandling implements Ordered {

    private final int order;

    public Guard4jAccessDeniedHandler(ErrorResolver resolver,
                                      ErrorLogger logger,
                                      ErrorMetrics metrics,
                                      ErrorSerializer serializer,
                                      DebugInfo debugInfo,
                                      int handlerOrder) {
        super(resolver, logger, metrics, serializer, debugInfo);
        this.order = handlerOrder == Integer.MIN_VALUE ? handlerOrder : handlerOrder - 1;
    }

    @Override
    public int getOrder() {
        return order;
    }

    // Spring also comes here when the denial is only the cause of what was thrown.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handle(AccessDeniedException denied, Exception thrown, HttpServletRequest req) {
        if (thrown instanceof Guard4jException) {
            return processException(thrown, req);   // the application has named the error
        }
        if (SecurityContextHolder.getContext().getAuthentication() instanceof AnonymousAuthenticationToken) {
            throw denied;
        }
        return processException(denied, req);
    }
}
