package dev.guard4j.spring.error;

import dev.guard4j.error.Categorizable;
import dev.guard4j.spring.api.ErrorMetrics;
import dev.guard4j.error.WebError;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;


/**
 * Default {@link ErrorMetrics} that records error counters via Micrometer.
 *
 * <p>Metric name: {@code {prefix}.http.errors}, with the same prefix as the event metrics
 * ({@link dev.guard4j.spring.autoconfigure.Guard4jProperties#effectiveMetricsPrefix(String)}).
 * One count per handled error. Tags, all of low cardinality: {@code error} (error name),
 * {@code status} (HTTP status) and {@code category} ({@code NONE} if not {@link Categorizable};
 * every series has the same tag keys, as Prometheus requires). Paths, user IDs and other free
 * values are never tags.
 */
public class MicrometerErrorMetrics implements ErrorMetrics {

    private final MeterRegistry meterRegistry;
    private final String prefix;

    public MicrometerErrorMetrics(MeterRegistry meterRegistry, String prefix) {
        this.meterRegistry = meterRegistry;
        this.prefix = prefix;
    }

    @Override
    public void record(WebError error) {
        // Micrometer returns the existing counter for the same name and tags; no own cache needed.
        Counter.builder(prefix + ".http.errors")
            .description("Guard4j error counter")
            .tag("error", error.name())
            .tag("status", String.valueOf(error.httpStatus().value()))
            .tag("category", error instanceof Categorizable c ? c.category().name() : "NONE")
            .register(meterRegistry)
            .increment();
    }
}
