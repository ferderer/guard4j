package dev.guard4j.spring.internal.observability;

import dev.guard4j.Measured;
import dev.guard4j.MetricTag;
import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.distribution.DistributionStatisticConfig;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Own meters against the real Prometheus exporter (ADR-016): every sample the meters accept reaches
 * the scrape, and the shared counter keeps its tag keys.
 */
class PrometheusExportTest {

    enum Section { BLOG }

    record PageServed(@MetricTag Section section, @Measured Duration duration) implements ObservableEvent {}

    record Events(@MetricTag boolean flag) implements ObservableEvent {}

    record Job(@MetricTag boolean ok) implements ObservableEvent {}

    record Read(@Measured long size) implements ObservableEvent {}
    record Write(@Measured long size) implements ObservableEvent {}

    /** Longer than Micrometer's long nanoseconds, next to a valid measurement. */
    record Slow(@Measured Duration took, @Measured long size) implements ObservableEvent {}

    private final PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
    private final MicrometerEventMetrics metrics = new MicrometerEventMetrics(registry);

    PrometheusExportTest() {
        // As Boot's distribution properties would: histograms (le) and percentiles (quantile).
        registry.config().meterFilter(new MeterFilter() {
            @Override
            public DistributionStatisticConfig configure(Meter.Id id, DistributionStatisticConfig config) {
                return DistributionStatisticConfig.builder().percentilesHistogram(true).percentiles(0.5).build()
                    .merge(config);
            }
        });
    }

    @Test
    void samplesReachTheScrape() {
        metrics.record(new PageServed(Section.BLOG, Duration.ofMillis(20)), Severity.INFO);
        metrics.record(new Events(true), Severity.INFO);
        metrics.record(new Job(true), Severity.INFO);
        metrics.record(new Read(10), Severity.INFO);
        metrics.record(new Write(20), Severity.INFO);

        var scrape = registry.scrape();

        assertThat(scrape)
            .contains("guard4j_event_page_served_duration_seconds_count{level=\"info\",section=\"blog\"} 1")
            .contains("guard4j_event_events_total{flag=\"true\",level=\"info\"} 1.0")
            .contains("guard4j_events_total{event_type=\"events\",level=\"info\"} 1.0")
            .contains("guard4j_event_job_total{level=\"info\",ok=\"true\"} 1.0")
            .contains("guard4j_event_read_size_sum{level=\"info\"} 10.0")
            .contains("guard4j_event_write_size_sum{level=\"info\"} 20.0");
    }

    @Test
    void anOverflowingDurationIsNotRecordedAndTheOtherMeasurementsAre() {
        metrics.record(new Slow(Duration.ofSeconds(Long.MAX_VALUE), 5), Severity.INFO);
        metrics.record(new Slow(Duration.ofMillis(3), 7), Severity.INFO);

        assertThat(registry.scrape())
            .contains("guard4j_event_slow_took_seconds_count{level=\"info\"} 1")
            .contains("guard4j_event_slow_size_count{level=\"info\"} 2")
            .contains("guard4j_event_slow_size_sum{level=\"info\"} 12.0");
    }

    @Test
    void everyChildOfACompositeGetsTheMeter() {
        var other = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        var composite = new CompositeMeterRegistry();
        composite.add(registry);
        composite.add(other);
        var behindComposite = new MicrometerEventMetrics(composite);

        behindComposite.record(new Job(true), Severity.INFO);

        assertThat(registry.scrape()).contains("guard4j_event_job_total{level=\"info\",ok=\"true\"} 1.0");
        assertThat(other.scrape()).contains("guard4j_event_job_total{level=\"info\",ok=\"true\"} 1.0");
    }

}
