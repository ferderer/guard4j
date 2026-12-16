package dev.guard4j.spring.error;

import dev.guard4j.error.Categorizable;
import dev.guard4j.error.Category;
import dev.guard4j.error.Guard4jException;
import dev.guard4j.error.Severity;
import dev.guard4j.error.Severable;
import dev.guard4j.spring.api.ErrorLogger;
import dev.guard4j.error.WebError;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Default {@link ErrorLogger}: one line at the severity that {@link SeverityOverrides} gives the
 * error. If that level is disabled, neither request nor cause is read.
 *
 * <ul>
 *   <li>every line: status, error name, method, path and the type of the exception</li>
 *   <li>{@code TRACE}, {@code DEBUG}, {@code INFO}: nothing more</li>
 *   <li>{@code WARN}: for {@code Category.EXTERNAL}, {@code SYSTEM} and {@code INTERNAL} also the
 *       message of the cause</li>
 *   <li>{@code ERROR}, {@code FATAL}: for these categories, and for errors without a category, also
 *       the cause with its stack trace</li>
 * </ul>
 */
public class LevelCategoryErrorLogger implements ErrorLogger {

    static final String VIOLATION_PATHS = LevelCategoryErrorLogger.class.getName() + ".violationPaths";

    private static final Logger log = LoggerFactory.getLogger(LevelCategoryErrorLogger.class);

    private final SeverityOverrides severities;

    public LevelCategoryErrorLogger() {
        this(SeverityOverrides.NONE);
    }

    public LevelCategoryErrorLogger(SeverityOverrides severities) {
        this.severities = severities;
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
        var type = typeOf(cause);
        var paths = request.getAttribute(VIOLATION_PATHS);
        if (paths != null) {
            type += " " + paths;
        }

        switch (severity) {
            case TRACE -> log.trace(msg, status, name, method, uri, type);
            case DEBUG -> log.debug(msg, status, name, method, uri, type);
            case INFO  -> log.info(msg, status, name, method, uri, type);
            case WARN  -> {
                if (withCause) log.warn(msg + " — {}", status, name, method, uri, type, cause.getMessage());
                else           log.warn(msg, status, name, method, uri, type);
            }
            case ERROR, FATAL -> {
                if (withCause) log.error(msg, status, name, method, uri, type, cause);
                else           log.error(msg, status, name, method, uri, type);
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

    private boolean shouldIncludeCause(WebError error, Severity severity) {
        // External failures always include cause for diagnostics
        if (error instanceof Categorizable c) {
            return c.category() == Category.EXTERNAL || c.category() == Category.SYSTEM
                || c.category() == Category.INTERNAL;
        }
        return severity == Severity.ERROR || severity == Severity.FATAL;
    }
}
