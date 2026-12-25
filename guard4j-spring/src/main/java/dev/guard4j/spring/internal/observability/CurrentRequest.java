package dev.guard4j.spring.internal.observability;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.ClassUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * The current servlet request, if there is one. Events are also emitted by applications without a
 * web stack, so the servlet types are only loaded when they are present.
 */
final class CurrentRequest {

    private static final boolean SERVLET = isPresent("jakarta.servlet.http.HttpServletRequest")
        && isPresent("org.springframework.web.context.request.ServletRequestAttributes");

    /** Request attribute: the thread on which the MDC holds the context of the request. */
    static final String CONTEXT_IN_MDC = CurrentRequest.class.getName() + ".contextInMdc";

    private CurrentRequest() {
    }

    /** True behind the last {@link ContextMdcFilter}, on the thread that runs it. */
    static boolean contextIsInMdc() {
        return attribute(CONTEXT_IN_MDC) == Thread.currentThread();
    }

    static String header(String name) {
        return SERVLET ? Servlet.header(name) : null;
    }

    static Object attribute(String name) {
        return SERVLET ? Servlet.attribute(name) : null;
    }

    private static boolean isPresent(String type) {
        return ClassUtils.isPresent(type, CurrentRequest.class.getClassLoader());
    }

    private static final class Servlet {

        static String header(String name) {
            var request = request();
            return request != null ? request.getHeader(name) : null;
        }

        static Object attribute(String name) {
            var request = request();
            return request != null ? request.getAttribute(name) : null;
        }

        private static HttpServletRequest request() {
            return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest() : null;
        }
    }
}
