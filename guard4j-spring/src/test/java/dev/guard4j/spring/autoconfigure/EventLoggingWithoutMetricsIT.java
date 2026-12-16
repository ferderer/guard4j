package dev.guard4j.spring.autoconfigure;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;
import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.spring.error.MicrometerErrorMetrics;
import dev.guard4j.spring.observability.EventMetrics;
import dev.guard4j.spring.observability.SpringObservabilityProcessor;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Events are logged without a MeterRegistry (no Actuator) and without Micrometer on the
 * classpath; only the metrics are missing then (review finding 1).
 */
class EventLoggingWithoutMetricsIT {

    record OrderPlaced() implements ObservableEvent {}

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class));

    @Test
    void logsEventsWithoutAMeterRegistry() {
        contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(MeterRegistry.class);
            assertThat(context).doesNotHaveBean(EventMetrics.class);
            assertThat(context.getBean(ErrorMetrics.class)).isNotInstanceOf(MicrometerErrorMetrics.class);
            assertLogged(context.getBean(SpringObservabilityProcessor.class));
        });
    }

    @Test
    void logsEventsWithoutMicrometerOnTheClasspath() {
        contextRunner
            .withClassLoader(new FilteredClassLoader("io.micrometer"))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(EventMetrics.class);
                assertLogged(context.getBean(SpringObservabilityProcessor.class));
            });
    }

    private static void assertLogged(SpringObservabilityProcessor processor) {
        var logger = (Logger) LoggerFactory.getLogger("com.example.Shop");
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            processor.processWithSeverity(new OrderPlaced(), Severity.INFO, "com.example.Shop");
        } finally {
            logger.detachAppender(appender);
        }
        assertThat(appender.list).hasSize(1);
    }
}
