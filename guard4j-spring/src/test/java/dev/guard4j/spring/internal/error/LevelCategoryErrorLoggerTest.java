package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.error.SpringError;
import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;
import dev.guard4j.error.HttpStatus;
import dev.guard4j.error.WebError;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import dev.guard4j.error.Severity;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class LevelCategoryErrorLoggerTest {

    /** Has an HTTP status, but neither severity nor category. */
    enum StatusOnlyError implements WebError {
        TEAPOT;

        @Override
        public HttpStatus httpStatus() {
            return new HttpStatus(418);
        }

        @Override
        public String message() {
            return "I'm a teapot";
        }
    }

    @Test
    void logsErrorThatIsNotSeverable() {
        var request = new MockHttpServletRequest("GET", "/tea");

        assertThatCode(() -> new LevelCategoryErrorLogger(Map.of())
                .log(StatusOnlyError.TEAPOT, new RuntimeException("boom"), request))
            .doesNotThrowAnyException();
    }

    /** Part of the contract with applications: levels and log pipelines name it (ADR-022). */
    @Test
    void theErrorLineHasAFixedLoggerName() {
        var root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        root.addAppender(appender);
        try {
            new LevelCategoryErrorLogger(Map.of())
                .log(SpringError.METHOD_NOT_ALLOWED, null, new MockHttpServletRequest("GET", "/x"));
        } finally {
            root.detachAppender(appender);
        }

        assertThat(appender.list).singleElement().extracting(ILoggingEvent::getLoggerName).isEqualTo("dev.guard4j.errors");
    }

    @Test
    void levelOverrideChangesTheLogLevel() {
        var logger = (Logger) LoggerFactory.getLogger("dev.guard4j.errors");
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            new LevelCategoryErrorLogger(Map.of("ENDPOINT_NOT_FOUND", Severity.WARN))
                .log(SpringError.ENDPOINT_NOT_FOUND, new RuntimeException("x"), new MockHttpServletRequest("GET", "/x"));
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).singleElement().extracting(ILoggingEvent::getLevel).isEqualTo(Level.WARN);
    }

    @Test
    void everyLineNamesTheExceptionTypeButNotItsMessage() {
        var logger = (Logger) LoggerFactory.getLogger("dev.guard4j.errors");
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            var request = new MockHttpServletRequest("DELETE", "/x");
            var log = new LevelCategoryErrorLogger(Map.of());
            log.log(SpringError.METHOD_NOT_ALLOWED, new IllegalStateException("s3cret"), request);
            log.log(SpringError.ENDPOINT_NOT_FOUND, null, request);
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
            "405 METHOD_NOT_ALLOWED — DELETE /x (IllegalStateException)",
            "404 ENDPOINT_NOT_FOUND — DELETE /x");
    }

    @Test
    void everyLevelAppendsExposedAndLogContext() {
        var logger = (Logger) LoggerFactory.getLogger("dev.guard4j.errors");
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.TRACE);
        try {
            var request = new MockHttpServletRequest("GET", "/x");
            for (var severity : Severity.values()) {
                new LevelCategoryErrorLogger(Map.of("RESOURCE_NOT_FOUND", severity))
                    .log(CoreError.RESOURCE_NOT_FOUND, new Guard4jException(CoreError.RESOURCE_NOT_FOUND,
                        new IllegalStateException("cause")).expose("id", 7).log("claim", "groups"), request);
            }
        } finally {
            logger.setLevel(null);
            logger.detachAppender(appender);
        }

        assertThat(appender.list).hasSize(Severity.values().length)
            .extracting(ILoggingEvent::getFormattedMessage)
            .allSatisfy(line -> assertThat(line)
                .startsWith("404 RESOURCE_NOT_FOUND — GET /x (IllegalStateException) id=7 claim=groups"));
    }

    @Test
    void contextCannotStartALineOfItsOwn() {
        var logger = (Logger) LoggerFactory.getLogger("dev.guard4j.errors");
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            new LevelCategoryErrorLogger(Map.of()).log(CoreError.RESOURCE_NOT_FOUND,
                new Guard4jException(CoreError.RESOURCE_NOT_FOUND)
                    .expose("slug", "x\r\n500 INTERNAL_ERROR — GET /admin").log("raw", java.util.List.of("a\nb")),
                new MockHttpServletRequest("GET", "/x"));
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).singleElement().extracting(ILoggingEvent::getFormattedMessage).isEqualTo(
            "404 RESOURCE_NOT_FOUND — GET /x slug=x\\r\\n500 INTERNAL_ERROR — GET /admin raw=[a\\nb]");
    }

    @Test
    void aDisabledLevelReadsNeitherRequestNorCause() {
        var logger = (Logger) LoggerFactory.getLogger("dev.guard4j.errors");
        var request = mock(HttpServletRequest.class);
        var cause = mock(RuntimeException.class);
        logger.setLevel(Level.ERROR);
        try {
            new LevelCategoryErrorLogger(Map.of()).log(SpringError.ENDPOINT_NOT_FOUND, cause, request);
        } finally {
            logger.setLevel(null);
        }

        verifyNoInteractions(request, cause);
    }

    @Test
    void severityFallsBackToTheEnumAndThenToError() {
        var overrides = new SeverityOverrides(Map.of());
        assertThat(overrides.severityOf(SpringError.ENDPOINT_NOT_FOUND)).isEqualTo(Severity.INFO);
        assertThat(overrides.severityOf(StatusOnlyError.TEAPOT)).isEqualTo(Severity.ERROR);
    }
}
