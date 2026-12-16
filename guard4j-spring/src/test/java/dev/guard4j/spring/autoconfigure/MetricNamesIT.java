package dev.guard4j.spring.autoconfigure;

import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;
import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.spring.error.SpringError;
import dev.guard4j.spring.observability.SpringObservabilityProcessor;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The two default meter sources of a handled error, {@link ErrorMetrics} and the event processor,
 * use the same prefix and distinct meter names.
 */
class MetricNamesIT {

    record TestEvent() implements ObservableEvent {}

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class))
        .withUserConfiguration(MeterRegistryConfiguration.class);

    @Test
    void errorCounterAndEventMetersShareThePrefixAndHaveDistinctNames() {
        contextRunner
            .withPropertyValues("spring.application.name=user-service", "guard4j.observability.metrics-prefix=custom")
            .run(context -> {
                context.getBean(ErrorMetrics.class).record(SpringError.ENDPOINT_NOT_FOUND);
                context.getBean(SpringObservabilityProcessor.class)
                    .processWithSeverity(new TestEvent(), Severity.ERROR, "test");

                var registry = context.getBean(MeterRegistry.class);
                assertThat(registry.find("custom.http.errors").counter()).isNotNull();
                assertThat(registry.find("custom.errors").meter()).as("no timer since review 2").isNull();
                assertThat(registry.find("custom.events").counter()).isNotNull();

                var typesByName = registry.getMeters().stream().collect(Collectors.groupingBy(
                    m -> m.getId().getName(),
                    Collectors.mapping(m -> m.getId().getType(), Collectors.<Meter.Type>toSet())));
                assertThat(typesByName).allSatisfy((name, types) -> assertThat(types).as(name).hasSize(1));
            });
    }

    @Configuration
    static class MeterRegistryConfiguration {
        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }
}
