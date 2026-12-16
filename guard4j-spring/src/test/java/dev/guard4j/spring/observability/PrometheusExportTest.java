package dev.guard4j.spring.observability;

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

    record Request(@Measured Duration lookup, @Measured Duration lookupSeconds) implements ObservableEvent {}

    record Job(@MetricTag boolean ok) implements ObservableEvent {}

    record JobTotal(@MetricTag boolean ok) implements ObservableEvent {}

    record Read(@Measured long size) implements ObservableEvent {}
    record Write(@Measured long size) implements ObservableEvent {}

    /** A timer and a summary that both export as {@code app_event_mixed_time_total_seconds}. */
    record Mixed(@Measured Duration timeTotal, @Measured long timeTotalSeconds) implements ObservableEvent {}

    /** Prometheus adds {@code le} to histograms itself. */
    record Bucketed(@MetricTag boolean le, @Measured Duration duration) implements ObservableEvent {}

    /** Prometheus adds {@code quantile} to summaries itself. */
    record Quantiled(@MetricTag boolean quantile, @Measured long size) implements ObservableEvent {}

    /** Both tags export as the label {@code item_}. */
    record Items(@MetricTag boolean item$, @MetricTag boolean item_) implements ObservableEvent {}

    /** Longer than Micrometer's long nanoseconds, next to a valid measurement. */
    record Slow(@Measured Duration took, @Measured long size) implements ObservableEvent {}

    private final PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
    private final MicrometerEventMetrics metrics = new MicrometerEventMetrics(registry, "app");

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
    void acceptedSamplesReachTheScrapeAndCollisionsDoNotOverwriteThem() {
        metrics.record(new PageServed(Section.BLOG, Duration.ofMillis(20)), Severity.INFO);
        metrics.record(new Events(true), Severity.INFO);
        metrics.record(new Request(Duration.ofMillis(1), Duration.ofMillis(2)), Severity.INFO);
        metrics.record(new Job(true), Severity.INFO);
        metrics.record(new JobTotal(false), Severity.INFO);
        metrics.record(new Read(10), Severity.INFO);
        metrics.record(new Write(20), Severity.INFO);

        var scrape = registry.scrape();

        assertThat(scrape)
            .contains("app_event_page_served_duration_seconds_count{level=\"info\",section=\"blog\"} 1")
            .contains("app_event_events_total{flag=\"true\",level=\"info\"} 1.0")
            .contains("app_events_total{event_type=\"events\",level=\"info\"} 1.0")
            .contains("app_event_job_total{level=\"info\",ok=\"true\"} 1.0")
            .doesNotContain("ok=\"false\"")
            .doesNotContain("app_event_request")
            .contains("app_event_read_size_sum{level=\"info\"} 10.0")
            .contains("app_event_write_size_sum{level=\"info\"} 20.0");
    }

    @Test
    void timersAndSummariesAreComparedInTheExportersOrderOfRules() {
        metrics.record(new Mixed(Duration.ofMillis(1), 2), Severity.INFO);

        assertThat(registry.scrape()).doesNotContain("app_event_mixed");
    }

    @Test
    void tagsThatBecomeReservedOrRepeatedLabelsAreRejectedAndTheScrapeSurvives() {
        metrics.record(new Bucketed(true, Duration.ofMillis(1)), Severity.INFO);
        metrics.record(new Quantiled(true, 1), Severity.INFO);
        metrics.record(new Items(true, false), Severity.INFO);
        metrics.record(new PageServed(Section.BLOG, Duration.ofMillis(20)), Severity.INFO);

        assertThat(registry.scrape())
            .doesNotContain("app_event_bucketed", "app_event_quantiled", "app_event_items")
            .contains("app_events_total{event_type=\"items\",level=\"info\"} 1.0")
            .contains("app_event_page_served_duration_seconds_bucket{level=\"info\",section=\"blog\",le=");
    }

    @Test
    void anOverflowingDurationIsNotRecordedAndTheOtherMeasurementsAre() {
        metrics.record(new Slow(Duration.ofSeconds(Long.MAX_VALUE), 5), Severity.INFO);
        metrics.record(new Slow(Duration.ofMillis(3), 7), Severity.INFO);

        assertThat(registry.scrape())
            .contains("app_event_slow_took_seconds_count{level=\"info\"} 1")
            .contains("app_event_slow_size_count{level=\"info\"} 2")
            .contains("app_event_slow_size_sum{level=\"info\"} 12.0");
    }

    /** Each child exports on its own: the same names in two of them are no collision. */
    @Test
    void twoChildrenWithTheSameConventionBothGetTheMeter() {
        var other = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        var composite = new CompositeMeterRegistry();
        composite.add(registry);
        composite.add(other);
        var behindComposite = new MicrometerEventMetrics(composite, "app");

        behindComposite.record(new Job(true), Severity.INFO);

        assertThat(registry.scrape()).contains("app_event_job_total{level=\"info\",ok=\"true\"} 1.0");
        assertThat(other.scrape()).contains("app_event_job_total{level=\"info\",ok=\"true\"} 1.0");
    }

    @Test
    void behindACompositeTheChildRegistriesConventionsApply() {
        var composite = new CompositeMeterRegistry();
        composite.add(registry);
        var behindComposite = new MicrometerEventMetrics(composite, "app");

        behindComposite.record(new Mixed(Duration.ofMillis(1), 2), Severity.INFO);
        behindComposite.record(new Items(true, false), Severity.INFO);
        behindComposite.record(new PageServed(Section.BLOG, Duration.ofMillis(20)), Severity.INFO);

        assertThat(registry.scrape())
            .doesNotContain("app_event_mixed", "app_event_items")
            .contains("app_event_page_served_duration_seconds_count{level=\"info\",section=\"blog\"} 1");
    }
}
