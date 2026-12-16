package dev.guard4j.spring.error;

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
            return HttpStatus.of(418, "I'm a teapot");
        }

        @Override
        public String message() {
            return "I'm a teapot";
        }
    }

    @Test
    void logsErrorThatIsNotSeverable() {
        var request = new MockHttpServletRequest("GET", "/tea");

        assertThatCode(() -> new LevelCategoryErrorLogger()
                .log(StatusOnlyError.TEAPOT, new RuntimeException("boom"), request))
            .doesNotThrowAnyException();
    }

    @Test
    void levelOverrideChangesTheLogLevel() {
        var logger = (Logger) LoggerFactory.getLogger(LevelCategoryErrorLogger.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            new LevelCategoryErrorLogger(new SeverityOverrides(Map.of("ENDPOINT_NOT_FOUND", Severity.WARN)))
                .log(SpringError.ENDPOINT_NOT_FOUND, new RuntimeException("x"), new MockHttpServletRequest("GET", "/x"));
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).singleElement().extracting(ILoggingEvent::getLevel).isEqualTo(Level.WARN);
    }

    @Test
    void everyLineNamesTheExceptionTypeButNotItsMessage() {
        var logger = (Logger) LoggerFactory.getLogger(LevelCategoryErrorLogger.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            var request = new MockHttpServletRequest("DELETE", "/x");
            var log = new LevelCategoryErrorLogger();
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
    void aDisabledLevelReadsNeitherRequestNorCause() {
        var logger = (Logger) LoggerFactory.getLogger(LevelCategoryErrorLogger.class);
        var request = mock(HttpServletRequest.class);
        var cause = mock(RuntimeException.class);
        logger.setLevel(Level.ERROR);
        try {
            new LevelCategoryErrorLogger().log(SpringError.ENDPOINT_NOT_FOUND, cause, request);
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
