package dev.guard4j.spring.internal.error;

import dev.guard4j.error.Categorizable;
import dev.guard4j.error.Category;
import dev.guard4j.error.Guard4jException;
import dev.guard4j.error.Severity;
import dev.guard4j.spring.api.ErrorLogger;
import dev.guard4j.error.WebError;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * Default {@link ErrorLogger}: one line at the severity that {@link SeverityOverrides} gives the
 * error. If that level is disabled, neither request nor cause is read. The logger has a fixed name, not
 * that of this class: applications configure it (ADR-022).
 *
 * <ul>
 *   <li>every line: status, error name, method, path and the type of the exception, then what a
 *       {@link Guard4jException} exposes and its log context, each as {@code key=value}; for a
 *       {@code ConstraintViolationException} the full paths of its violations</li>
 *   <li>{@code TRACE}, {@code DEBUG}, {@code INFO}: nothing more</li>
 *   <li>{@code WARN}: for {@code Category.EXTERNAL}, {@code SYSTEM} and {@code INTERNAL} also the
 *       message of the cause</li>
 *   <li>{@code ERROR}, {@code FATAL}: for these categories, and for errors without a category, also
 *       the cause with its stack trace</li>
 * </ul>
 *
 * <p>For a {@link Guard4jException} the message at {@code WARN} is its own, the error's message; the
 * stack trace at {@code ERROR} contains its cause with the messages of the whole chain. Applications
 * rely on this when they decide whether a cause may be passed (ADR-020).
 */
public class LevelCategoryErrorLogger implements ErrorLogger {

    private static final Logger log = LoggerFactory.getLogger("dev.guard4j.errors");

    private final SeverityOverrides severities;

    /** @param levelOverrides {@code guard4j.level-overrides}: error name to severity */
    public LevelCategoryErrorLogger(Map<String, Severity> levelOverrides) {
        this.severities = new SeverityOverrides(levelOverrides);
    }

    @Override
    public void log(WebError error, Throwable cause, HttpServletRequest request) {
        var severity = severities.severityOf(error);
        if (!isEnabled(severity)) {
            return;
        }
        var msg = "{} {} — {} {}{}";
        var name    = error.name();
        var status  = error.httpStatus().value();
        var method  = request.getMethod();
        // On the /error dispatch the request URI is "/error"; the failed one is in the attribute.
        var uri     = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String failed
            ? failed : request.getRequestURI();

        var withCause = cause != null && shouldIncludeCause(error, severity);
        var detail = typeOf(cause);
        if (ValidationErrors.isConstraintViolation(cause)) {
            var paths = ConstraintViolations.paths(cause);
            detail += paths.isEmpty() ? "" : " " + paths;
        }
        if (cause instanceof Guard4jException g) {
            detail += context(g);
        }

        switch (severity) {
            case TRACE -> log.trace(msg, status, name, method, uri, detail);
            case DEBUG -> log.debug(msg, status, name, method, uri, detail);
            case INFO  -> log.info(msg, status, name, method, uri, detail);
            case WARN  -> {
                if (withCause) log.warn(msg + " — {}", status, name, method, uri, detail, cause.getMessage());
                else           log.warn(msg, status, name, method, uri, detail);
            }
            case ERROR, FATAL -> {
                if (withCause) log.error(msg, status, name, method, uri, detail, cause);
                else           log.error(msg, status, name, method, uri, detail);
            }
        }
    }

    private static boolean isEnabled(Severity severity) {
        return switch (severity) {
            case TRACE -> log.isTraceEnabled();
            case DEBUG -> log.isDebugEnabled();
            case INFO -> log.isInfoEnabled();
            case WARN -> log.isWarnEnabled();
            case ERROR, FATAL -> log.isErrorEnabled();
        };
    }

    /**
     * The error name groups several exception types. Only the type is logged here: a message can
     * repeat what the client sent.
     */
    private static String typeOf(Throwable cause) {
        var thrown = cause instanceof Guard4jException ? cause.getCause() : cause;
        return thrown == null ? "" : " (" + thrown.getClass().getSimpleName() + ")";
    }

    /**
     * Exposed values first, then the log context, in the order the exception got them. Line breaks are
     * escaped: values can come from the client, and must not start a log line of their own.
     */
    private static String context(Guard4jException exception) {
        var context = new StringBuilder();
        exception.exposed().forEach((key, value) -> append(context, key, value));
        exception.logContext().forEach((key, value) -> append(context, key, value));
        return context.toString();
    }

    private static void append(StringBuilder context, String key, Object value) {
        context.append(' ').append(oneLine(key)).append('=').append(oneLine(String.valueOf(value)));
    }

    private static String oneLine(String text) {
        return text.replace("\r", "\\r").replace("\n", "\\n");
    }

    private boolean shouldIncludeCause(WebError error, Severity severity) {
        // External failures always include cause for diagnostics
        if (error instanceof Categorizable c) {
            return c.category() == Category.EXTERNAL || c.category() == Category.SYSTEM
                || c.category() == Category.INTERNAL;
        }
        return severity == Severity.ERROR || severity == Severity.FATAL;
    }
}
