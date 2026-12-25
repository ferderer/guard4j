package dev.guard4j.spring.autoconfigure;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import dev.guard4j.spring.api.ErrorLogger;
import dev.guard4j.spring.error.SpringError;
import dev.guard4j.spring.internal.error.LevelCategoryErrorLogger;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code guard4j.level-overrides.<ERROR_NAME>} changes the level of the error's log line. */
class LevelOverridesIT {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class));

    @Test
    void overrideChangesTheLevelOfThisErrorOnly() {
        var logger = (Logger) LoggerFactory.getLogger(LevelCategoryErrorLogger.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            contextRunner
                .withPropertyValues("guard4j.level-overrides.ENDPOINT_NOT_FOUND=warn")
                .run(context -> {
                    var errorLogger = context.getBean(ErrorLogger.class);
                    errorLogger.log(SpringError.ENDPOINT_NOT_FOUND, null, new MockHttpServletRequest("GET", "/x"));
                    errorLogger.log(SpringError.NOT_ACCEPTABLE, null, new MockHttpServletRequest("GET", "/x"));
                });
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).extracting(ILoggingEvent::getLevel).containsExactly(Level.WARN, Level.INFO);
    }

    @Test
    void invalidSeverityFailsAtStartup() {
        contextRunner
            .withPropertyValues("guard4j.level-overrides.ENDPOINT_NOT_FOUND=LOUD")
            .run(context -> assertThat(context).hasFailed());
    }
}
