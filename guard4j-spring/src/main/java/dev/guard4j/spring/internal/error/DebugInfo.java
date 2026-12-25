package dev.guard4j.spring.internal.error;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Exception details in the response for development: {@code guard4j.include-debug-info} adds
 * the exception class and message, {@code guard4j.include-stack-trace} the stack trace, both
 * under {@code data.debug}. Both default to false; never enable them in production.
 *
 * <p>Only responses for exceptions get debug info. Failed input validation gets none: the messages of its
 * exceptions can repeat the rejected values, which are never sent back (ADR-008).
 */
public record DebugInfo(boolean includeException, boolean includeStackTrace) {

    Map<String, Object> addTo(Map<String, Object> data, Throwable ex) {
        if (!includeException && !includeStackTrace) {
            return data;
        }
        var debug = new LinkedHashMap<String, Object>();
        if (includeException) {
            debug.put("exception", ex.getClass().getName());
            debug.put("message", ex.getMessage());
        }
        if (includeStackTrace) {
            var trace = new StringWriter();
            ex.printStackTrace(new PrintWriter(trace));
            debug.put("stackTrace", trace.toString().lines().map(String::strip).toList());
        }
        var result = new LinkedHashMap<>(data);
        result.put("debug", debug);
        return result;
    }
}
