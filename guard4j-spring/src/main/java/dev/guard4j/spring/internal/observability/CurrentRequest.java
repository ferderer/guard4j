package dev.guard4j.spring.internal.observability;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.ClassUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * The current servlet request; without one, every value is {@code null}. Events are also emitted by
 * applications without a web stack, so the servlet types are only loaded when they are present.
 */
class CurrentRequest {

    private static final boolean SERVLET = isPresent("jakarta.servlet.http.HttpServletRequest")
        && isPresent("org.springframework.web.context.request.ServletRequestAttributes");

    private static final CurrentRequest NONE = new CurrentRequest();

    /** Request attribute: the thread on which the MDC holds the context of the request. */
    static final String CONTEXT_IN_MDC = CurrentRequest.class.getName() + ".contextInMdc";

    private CurrentRequest() {
    }

    /** The request bound to this thread; look it up once and ask it for every value. */
    static CurrentRequest get() {
        return SERVLET ? Servlet.current() : NONE;
    }

    /** True behind the last {@link ContextMdcFilter}, on the thread that runs it. */
    static boolean contextIsInMdc() {
        return get().attribute(CONTEXT_IN_MDC) == Thread.currentThread();
    }

    String header(String name) {
        return null;
    }

    Object attribute(String name) {
        return null;
    }

    private static boolean isPresent(String type) {
        return ClassUtils.isPresent(type, CurrentRequest.class.getClassLoader());
    }

    private static final class Servlet extends CurrentRequest {

        private final HttpServletRequest request;

        private Servlet(HttpServletRequest request) {
            this.request = request;
        }

        static CurrentRequest current() {
            return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? new Servlet(attributes.getRequest()) : NONE;
        }

        @Override
        String header(String name) {
            return request.getHeader(name);
        }

        @Override
        Object attribute(String name) {
            return request.getAttribute(name);
        }
    }
}
