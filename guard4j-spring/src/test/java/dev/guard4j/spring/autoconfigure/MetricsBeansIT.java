package dev.guard4j.spring.autoconfigure;

import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;
import dev.guard4j.observability.ObservabilityProcessor;
import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.spring.api.EventMetrics;
import dev.guard4j.spring.internal.error.Guard4jCatchAllExceptionHandler;
import dev.guard4j.spring.internal.error.MicrometerErrorMetrics;
import dev.guard4j.spring.internal.observability.MicrometerEventMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The defaults exist if there is a {@code MeterRegistry} ({@link EventLoggingWithoutMetricsIT}: none without) and
 * something that calls them;
 * beans of the application are always called.
 */
class MetricsBeansIT {

    private final WebApplicationContextRunner web = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class));

    @Test
    void theDefaultsExistWithAMeterRegistry() {
        web.withBean(MeterRegistry.class, SimpleMeterRegistry::new).run(context -> {
            assertThat(context).getBean(EventMetrics.class).isInstanceOf(MicrometerEventMetrics.class);
            assertThat(context).getBean(ErrorMetrics.class).isInstanceOf(MicrometerErrorMetrics.class);
        });
    }

    /** Nothing would call it. */
    @Test
    void noDefaultErrorMetricsWithoutTheErrorPath() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class))
            .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
            .run(MetricsBeansIT::assertOnlyEventMetrics);
        web.withBean(MeterRegistry.class, SimpleMeterRegistry::new)
            .withPropertyValues("guard4j.web.enabled=false")
            .run(MetricsBeansIT::assertOnlyEventMetrics);
    }

    private static void assertOnlyEventMetrics(ApplicationContext context) {
        assertThat(context.getBeansOfType(EventMetrics.class)).hasSize(1);
        assertThat(context.getBeansOfType(ErrorMetrics.class)).isEmpty();
    }

    @Test
    void beansOfTheApplicationAreCalledWithoutAMeterRegistry() {
        assertOwnBeansAreCalled(web);
    }

    @Test
    void beansOfTheApplicationReplaceTheDefaults() {
        assertOwnBeansAreCalled(web.withBean(MeterRegistry.class, SimpleMeterRegistry::new));
    }

    private static void assertOwnBeansAreCalled(WebApplicationContextRunner runner) {
        var calls = new ArrayList<String>();
        runner
            .withBean(EventMetrics.class, () -> (event, level) -> calls.add("event"))
            .withBean(ErrorMetrics.class, () -> error -> calls.add("error"))
            .run(context -> {
                assertThat(context).hasSingleBean(EventMetrics.class).hasSingleBean(ErrorMetrics.class);
                context.getBean(ObservabilityProcessor.class).process(new Ping(), Severity.INFO, "com.example.Shop");
                context.getBean(Guard4jCatchAllExceptionHandler.class)
                    .handle(new IllegalStateException("x"), new MockHttpServletRequest());
                assertThat(calls).containsExactly("event", "error");
            });
    }

    record Ping() implements ObservableEvent {}
}
