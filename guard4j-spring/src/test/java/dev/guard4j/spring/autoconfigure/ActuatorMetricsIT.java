package dev.guard4j.spring.autoconfigure;

import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.spring.api.EventMetrics;
import dev.guard4j.spring.internal.error.Guard4jCatchAllExceptionHandler;
import dev.guard4j.spring.internal.error.MicrometerErrorMetrics;
import dev.guard4j.spring.error.SpringError;
import dev.guard4j.spring.internal.observability.SpringObservabilityProcessor;
import io.micrometer.core.instrument.MeterRegistry;
import dev.guard4j.emitter.Emitter;
import dev.guard4j.Measured;
import dev.guard4j.MetricTag;
import dev.guard4j.ObservableEvent;
import io.micrometer.core.instrument.distribution.CountAtBucket;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletRequest;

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
            SimpleMetricsExportAutoConfiguration.class));

    @Test
    void usesTheAutoConfiguredMeterRegistry() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MeterRegistry.class);
            assertThat(context).hasSingleBean(SpringObservabilityProcessor.class);
            assertThat(context.getBean(ErrorMetrics.class)).isInstanceOf(MicrometerErrorMetrics.class);

            context.getBean(ErrorMetrics.class).record(SpringError.ENDPOINT_NOT_FOUND);
            assertThat(context.getBean(MeterRegistry.class).find("guard4j.http.errors").counter()).isNotNull();
        });
    }

    record PageServed(@MetricTag boolean bot, @Measured Duration duration) implements ObservableEvent {}

    /** ADR-016: an own meter has a stable name, so Boot's distribution properties apply to it. */
    @Test
    void appliesBootDistributionPropertiesToEventMeters() {
        contextRunner
            .withPropertyValues("management.metrics.distribution.slo.guard4j.event.page.served.duration=10ms,50ms")
            .run(context -> {
                Emitter.of(ActuatorMetricsIT.class).info(new PageServed(false, Duration.ofMillis(20)));

                var timer = context.getBean(MeterRegistry.class).get("guard4j.event.page.served.duration").timer();
                assertThat(timer.takeSnapshot().histogramCounts()).extracting(CountAtBucket::count)
                    .containsExactly(0.0, 1.0);
            });
    }

    /** ADR-021: the switch is Spring Boot's; the beans are called, but nothing under guard4j is recorded. */
    @Test
    void springBootSwitchesOffEveryMeterUnderGuard4j() {
        var off = contextRunner.withPropertyValues("management.metrics.enable.guard4j=false");

        off.run(context -> {
            recordEventAndError(context);
            assertThat(guard4jMeters(context)).isEmpty();
        });

        // Beans of the application that record under guard4j, and one meter elsewhere.
        off.withUserConfiguration(OwnMetrics.class).run(context -> {
            recordEventAndError(context);
            assertThat(guard4jMeters(context)).isEmpty();
            assertThat(context.getBean(MeterRegistry.class).get("shop.events").counter().count()).isEqualTo(1);
        });

        // Without the property, the same calls do record.
        contextRunner.run(context -> {
            recordEventAndError(context);
            assertThat(guard4jMeters(context)).containsExactlyInAnyOrder(
                "guard4j.events", "guard4j.event.page.served.duration", "guard4j.http.errors");
        });
        contextRunner.withUserConfiguration(OwnMetrics.class).run(context -> {
            recordEventAndError(context);
            assertThat(guard4jMeters(context)).containsExactlyInAnyOrder("guard4j.shop.events", "guard4j.shop.errors");
        });
    }

    private static void recordEventAndError(ApplicationContext context) {
        Emitter.of(ActuatorMetricsIT.class).info(new PageServed(false, Duration.ofMillis(20)));
        context.getBean(Guard4jCatchAllExceptionHandler.class)
            .handle(new IllegalStateException("x"), new MockHttpServletRequest());
    }

    private static List<String> guard4jMeters(ApplicationContext context) {
        return context.getBean(MeterRegistry.class).getMeters().stream()
            .map(meter -> meter.getId().getName()).filter(name -> name.startsWith("guard4j")).toList();
    }

    @Configuration(proxyBeanMethods = false)
    static class OwnMetrics {

        @Bean
        EventMetrics ownEventMetrics(MeterRegistry registry) {
            return (event, level) -> {
                registry.counter("guard4j.shop.events").increment();
                registry.counter("shop.events").increment();
            };
        }

        @Bean
        ErrorMetrics ownErrorMetrics(MeterRegistry registry) {
            return error -> registry.counter("guard4j.shop.errors").increment();
        }
    }

    /** ADR-021: the application is a tag of every meter, not part of its name. */
    @Test
    void theApplicationTagReachesEveryGuard4jMeter() {
        contextRunner
            .withPropertyValues("spring.application.name=user-service",
                "management.metrics.tags.application=${spring.application.name}")
            .run(context -> {
                context.getBean(ErrorMetrics.class).record(SpringError.ENDPOINT_NOT_FOUND);
                Emitter.of(ActuatorMetricsIT.class).info(new PageServed(false, Duration.ofMillis(20)));

                var registry = context.getBean(MeterRegistry.class);
                for (var name : new String[] {"guard4j.http.errors", "guard4j.events", "guard4j.event.page.served.duration"}) {
                    assertThat(registry.find(name).tag("application", "user-service").meter()).as(name).isNotNull();
                }
            });
    }
}
