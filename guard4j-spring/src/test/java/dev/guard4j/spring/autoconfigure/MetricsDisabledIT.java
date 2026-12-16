package dev.guard4j.spring.autoconfigure;

import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.spring.error.MicrometerErrorMetrics;
import dev.guard4j.spring.error.SpringError;
import dev.guard4j.spring.observability.EventMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code guard4j.observability.metrics-enabled=false} switches off both instrumentation paths,
 * event meters and the http.errors counter (review 2, finding 5).
 */
class MetricsDisabledIT {

    @Test
    void noGuard4jMetersWhenMetricsAreDisabled() {
        new WebApplicationContextRunner()
            .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
            .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class))
            .withPropertyValues("guard4j.observability.metrics-enabled=false")
            .run(context -> {
                assertThat(context).doesNotHaveBean(EventMetrics.class);
                assertThat(context.getBean(ErrorMetrics.class)).isNotInstanceOf(MicrometerErrorMetrics.class);
                context.getBean(ErrorMetrics.class).record(SpringError.ENDPOINT_NOT_FOUND);
                assertThat(context.getBean(MeterRegistry.class).getMeters()).isEmpty();
            });
    }
}
