package dev.guard4j.spring.error;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * One series per full tag set; meter identity comes from Micrometer (review 2, finding 6).
 */
class MicrometerErrorMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final MicrometerErrorMetrics metrics = new MicrometerErrorMetrics(registry, "app");

    @Test
    void oneSeriesPerErrorWithLowCardinalityTagsOnly() {
        metrics.record(SpringError.ENDPOINT_NOT_FOUND);
        metrics.record(SpringError.ENDPOINT_NOT_FOUND);

        var counter = registry.get("app.http.errors").counter();
        assertThat(counter.count()).isEqualTo(2.0);
        assertThat(counter.getId().getTags()).extracting(t -> t.getKey())
            .containsExactlyInAnyOrder("category", "error", "status");
    }

    /** Prometheus needs the same tag keys for every series of a meter name. */
    @Test
    void errorWithoutCategoryHasTheSameTagKeys() {
        metrics.record(SpringError.ENDPOINT_NOT_FOUND);
        metrics.record(StatusOnly.TEAPOT);            // not Categorizable

        assertThat(registry.find("app.http.errors").counters())
            .allSatisfy(c -> assertThat(c.getId().getTags()).extracting(t -> t.getKey())
                .containsExactlyInAnyOrder("category", "error", "status"));
        assertThat(registry.find("app.http.errors").tag("category", "NONE").counter()).isNotNull();
    }

    enum StatusOnly implements dev.guard4j.error.WebError {
        TEAPOT;
        @Override public dev.guard4j.error.HttpStatus httpStatus() { return dev.guard4j.error.HttpStatus.of(418, "I'm a teapot"); }
        @Override public String message() { return "teapot"; }
    }
}
