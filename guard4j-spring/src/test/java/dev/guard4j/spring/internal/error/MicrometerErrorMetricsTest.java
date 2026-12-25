package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.error.SpringError;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * One series per full tag set; meter identity comes from Micrometer (review 2, finding 6).
 */
class MicrometerErrorMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final MicrometerErrorMetrics metrics = new MicrometerErrorMetrics(registry);

    @Test
    void oneSeriesPerErrorWithLowCardinalityTagsOnly() {
        metrics.record(SpringError.ENDPOINT_NOT_FOUND);
        metrics.record(SpringError.ENDPOINT_NOT_FOUND);

        var counter = registry.get("guard4j.http.errors").counter();
        assertThat(counter.count()).isEqualTo(2.0);
        assertThat(counter.getId().getTags()).extracting(t -> t.getKey())
            .containsExactlyInAnyOrder("category", "error", "status");
    }

    /** Prometheus needs the same tag keys for every series of a meter name. */
    @Test
    void errorWithoutCategoryHasTheSameTagKeys() {
        metrics.record(SpringError.ENDPOINT_NOT_FOUND);
        metrics.record(StatusOnly.TEAPOT);            // not Categorizable

        assertThat(registry.find("guard4j.http.errors").counters())
            .allSatisfy(c -> assertThat(c.getId().getTags()).extracting(t -> t.getKey())
                .containsExactlyInAnyOrder("category", "error", "status"));
        assertThat(registry.find("guard4j.http.errors").tag("category", "NONE").counter()).isNotNull();
    }

    enum StatusOnly implements dev.guard4j.error.WebError {
        TEAPOT;
        @Override public dev.guard4j.error.HttpStatus httpStatus() { return new dev.guard4j.error.HttpStatus(418); }
        @Override public String message() { return "teapot"; }
    }
}
