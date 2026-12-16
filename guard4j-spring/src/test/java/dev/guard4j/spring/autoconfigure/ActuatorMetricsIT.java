package dev.guard4j.spring.autoconfigure;

import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.spring.error.MicrometerErrorMetrics;
import dev.guard4j.spring.error.SpringError;
import dev.guard4j.spring.observability.SpringObservabilityProcessor;
import io.micrometer.core.instrument.MeterRegistry;
import dev.guard4j.Guard4j;
import dev.guard4j.Measured;
import dev.guard4j.MetricTag;
import dev.guard4j.ObservableEvent;
import io.micrometer.core.instrument.distribution.CountAtBucket;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The MeterRegistry comes from Boot's metrics auto-configuration, as in an application with
 * Actuator, not from a user bean. Guard4j must run after it, otherwise its
 * {@code @ConditionalOnBean(MeterRegistry)} beans are skipped.
 */
class ActuatorMetricsIT {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(
            Guard4jAutoConfiguration.class,
            MetricsAutoConfiguration.class,
            CompositeMeterRegistryAutoConfiguration.class,
            SimpleMetricsExportAutoConfiguration.class))
        .withPropertyValues("guard4j.observability.metrics-prefix=app");

    @Test
    void usesTheAutoConfiguredMeterRegistry() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MeterRegistry.class);
            assertThat(context).hasSingleBean(SpringObservabilityProcessor.class);
            assertThat(context.getBean(ErrorMetrics.class)).isInstanceOf(MicrometerErrorMetrics.class);

            context.getBean(ErrorMetrics.class).record(SpringError.ENDPOINT_NOT_FOUND);
            assertThat(context.getBean(MeterRegistry.class).find("app.http.errors").counter()).isNotNull();
        });
    }

    record PageServed(@MetricTag boolean bot, @Measured Duration duration) implements ObservableEvent {}

    /** ADR-016: an own meter has a stable name, so Boot's distribution properties apply to it. */
    @Test
    void appliesBootDistributionPropertiesToEventMeters() {
        contextRunner
            .withPropertyValues("management.metrics.distribution.slo.app.event.page.served.duration=10ms,50ms")
            .run(context -> {
                Guard4j.getEmitter(ActuatorMetricsIT.class).info(new PageServed(false, Duration.ofMillis(20)));

                var timer = context.getBean(MeterRegistry.class).get("app.event.page.served.duration").timer();
                assertThat(timer.takeSnapshot().histogramCounts()).extracting(CountAtBucket::count)
                    .containsExactly(0.0, 1.0);
            });
    }
}
