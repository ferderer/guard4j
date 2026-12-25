package dev.guard4j.spring.autoconfigure;

import dev.guard4j.observability.ContextExtractor;
import dev.guard4j.spring.api.EventMetrics;
import dev.guard4j.spring.internal.observability.SpringObservabilityProcessor;
import dev.guard4j.spring.api.UserIdSource;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Integration tests for Guard4j observability auto-configuration.
 */
class Guard4jObservabilityAutoConfigurationIT {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(
            Guard4jAutoConfiguration.class
        ));

    @Test
    void shouldCreateObservabilityProcessorWhenMeterRegistryPresent() {
        contextRunner
            .withUserConfiguration(MeterRegistryConfiguration.class)
            .run(context -> {
                assertThat(context).hasSingleBean(SpringObservabilityProcessor.class);
                assertThat(context).hasSingleBean(MeterRegistry.class);
                assertThat(context).hasSingleBean(Guard4jProperties.class);
            });
    }

    @Test
    void shouldCreateObservabilityProcessorWithoutMeterRegistry() {
        // Events are logged without metrics (review finding 1); before, there was no processor at all.
        contextRunner
            .run(context -> {
                assertThat(context).hasSingleBean(SpringObservabilityProcessor.class);
                assertThat(context).doesNotHaveBean(MeterRegistry.class);
            });
    }

    @Test
    void shouldNotCreateObservabilityProcessorWhenDisabled() {
        contextRunner
            .withUserConfiguration(MeterRegistryConfiguration.class)
            .withPropertyValues("guard4j.observability.enabled=false")
            .run(context -> {
                assertThat(context).doesNotHaveBean(SpringObservabilityProcessor.class);
                assertThat(context).doesNotHaveBean(ContextExtractor.class);
                assertThat(context).doesNotHaveBean(EventMetrics.class);
                assertThat(context).doesNotHaveBean(UserIdSource.class);
                assertThat(context).hasSingleBean(MeterRegistry.class);
            });
    }

    @Configuration
    static class MeterRegistryConfiguration {

        @Bean
        public MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }
}
