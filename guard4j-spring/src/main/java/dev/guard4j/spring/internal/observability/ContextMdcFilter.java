package dev.guard4j.spring.internal.observability;

import dev.guard4j.observability.ContextExtractor;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Puts the values of the {@link ContextExtractor} into the MDC for the duration of a request, so
 * that every log line carries them, whoever writes it. A value that is already there, such as the
 * {@code traceId} of Micrometer Tracing, stays. Only what the filter added is removed again.
 *
 * <p>It is registered twice, because security filters should already log with the context while the
 * user is only known after them: the {@linkplain #ContextMdcFilter(ContextExtractor) first} filter
 * runs before Spring Security, the {@linkplain #userOnly second} after it and adds only the
 * {@code userId}.
 */
public class ContextMdcFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(ContextMdcFilter.class);
    private static final String ATTRIBUTE = ContextMdcFilter.class.getName();
    private static final String USER_ID = "userId";

    private final ContextExtractor extractor;
    private final boolean userOnly;

    public ContextMdcFilter(ContextExtractor extractor) {
        this(extractor, false);
    }

    private ContextMdcFilter(ContextExtractor extractor, boolean userOnly) {
        this.extractor = extractor;
        this.userOnly = userOnly;
    }

    /** The filter that runs after Spring Security: of the extractor's values it adds only the {@code userId}. */
    public static ContextMdcFilter userOnly(ContextExtractor extractor) {
        return new ContextMdcFilter(userIdOf(extractor), true);
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (!userOnly) {
            request.setAttribute(ATTRIBUTE, this);
        }
        var added = add((HttpServletRequest) request);
        if (userOnly) {
            request.setAttribute(CurrentRequest.CONTEXT_IN_MDC, Thread.currentThread());
        }
        try {
            chain.doFilter(request, response);
        } finally {
            if (userOnly) {
                request.removeAttribute(CurrentRequest.CONTEXT_IN_MDC);
            }
            added.forEach(MDC::remove);
        }
    }

    /**
     * Runs the action with what has become known since the filter ran. An error raised inside the
     * security filter chain is logged after authentication, but before the last registration.
     */
    public static void runWithContext(HttpServletRequest request, Runnable action) {
        var added = request.getAttribute(ATTRIBUTE) instanceof ContextMdcFilter filter
            ? filter.add(request) : List.<String>of();
        try {
            action.run();
        } finally {
            added.forEach(MDC::remove);
        }
    }

    private static ContextExtractor userIdOf(ContextExtractor extractor) {
        return () -> {
            if (MDC.get(USER_ID) != null) {
                return Map.of();
            }
            // Only the class itself can be asked for the ID alone: a subclass may change extractContext().
            var userId = extractor.getClass() == SpringContextExtractor.class
                ? ((SpringContextExtractor) extractor).userId().orElse(null)
                : extractor.extractContext().get(USER_ID);
            return userId == null ? Map.of() : Map.of(USER_ID, userId);
        };
    }

    /** @return the keys that were added */
    private List<String> add(HttpServletRequest request) {
        // This early, Spring has not bound the request yet; the extractor reads headers through it.
        var unbound = RequestContextHolder.getRequestAttributes() == null;
        if (unbound) {
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        }
        var added = List.<String>of();
        try {
            for (var entry : extractor.extractContext().entrySet()) {
                if (entry.getValue() != null && MDC.get(entry.getKey()) == null) {
                    if (added.isEmpty()) {
                        added = new ArrayList<>();
                    }
                    MDC.put(entry.getKey(), entry.getValue());
                    added.add(entry.getKey());
                }
            }
        } catch (RuntimeException e) {
            log.debug("Could not extract the request context", e);
        } finally {
            if (unbound) {
                RequestContextHolder.resetRequestAttributes();
            }
        }
        return added;
    }
}
