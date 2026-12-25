package dev.guard4j.spring.internal.observability;

import dev.guard4j.Measured;
import dev.guard4j.MetricTag;
import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Meters of their own for events with {@code @MetricTag} and {@code @Measured} components (ADR-016). */
@ExtendWith(OutputCaptureExtension.class)
class EventMetersTest {

    enum Section { BLOG, PROJECTS }

    record PageServed(@MetricTag Section section, @MetricTag boolean bot, @Measured Duration duration,
                      String path) implements ObservableEvent {}

    record Upload(@MetricTag Boolean resized, @Measured long sizeBytes, @Measured Integer pages) implements ObservableEvent {}

    record Signup(@MetricTag Section viaSection, String email) implements ObservableEvent {}

    record Unannotated(String path) implements ObservableEvent {}

    record OpenTag(@MetricTag String path) implements ObservableEvent {}

    record Muted(@MetricTag Section section) implements ObservableEvent {
        @Override
        public int metric() {
            return 0;
        }
    }

    /** Named like the shared counter: its own meter must not become {@code guard4j.events}. */
    record Events(@MetricTag boolean flag) implements ObservableEvent {}

    /** {@code guard4j.event.upload.size.bytes}, the meter of {@link Upload#sizeBytes()}. */
    record UploadSize(@Measured long bytes) implements ObservableEvent {}

    // Pairs with the same meter name and tag keys, but another type of meter

    record Reply(@MetricTag boolean bot, @Measured long size) implements ObservableEvent {}

    record ReplySize(@MetricTag boolean bot) implements ObservableEvent {}

    record Fetch(@MetricTag boolean bot, @Measured Duration time) implements ObservableEvent {}

    record FetchTime(@MetricTag boolean bot) implements ObservableEvent {}

    record CacheHit(@Measured Duration age) implements ObservableEvent {}

    record Cache(@Measured long hitAge) implements ObservableEvent {}

    record Bucket(@MetricTag Section section, @MetricTag boolean le) implements ObservableEvent {}

    record Share(@MetricTag Section quantile, @Measured long size) implements ObservableEvent {}

    record Shadowing(@MetricTag boolean level) implements ObservableEvent {}

    record TwiceTheKey(@MetricTag boolean fooBar, @MetricTag boolean foo_bar) implements ObservableEvent {}

    record TwiceTheName(@Measured long fooBar, @Measured long foo_bar) implements ObservableEvent {}

    record Timed(@Measured Duration duration, @Measured double amount) implements ObservableEvent {}

    record Access(String eventType, @Measured long size) implements ObservableEvent {}

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final MicrometerEventMetrics metrics = new MicrometerEventMetrics(registry);

    @Test
    void aDurationBecomesATimerTaggedWithTheMetricTagsAndTheLevel() {
        metrics.record(new PageServed(Section.BLOG, false, Duration.ofMillis(40), "/blog/a"), Severity.INFO);
        metrics.record(new PageServed(Section.BLOG, false, Duration.ofMillis(60), "/blog/b"), Severity.INFO);

        var timer = registry.get("guard4j.event.page.served.duration")
            .tag("section", "blog").tag("bot", "false").tag("level", "info").timer();
        assertThat(timer.count()).isEqualTo(2);
        assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(100);
        assertThat(timer.getId().getTags()).extracting(t -> t.getKey())
            .containsExactlyInAnyOrder("section", "bot", "level");
    }

    @Test
    void withMeasurementsThereIsNoExtraCounterButTheSharedCounterStays() {
        metrics.record(new PageServed(Section.BLOG, true, Duration.ofMillis(5), "/blog/a"), Severity.INFO);

        assertThat(registry.find("guard4j.event.page.served").meters()).isEmpty();
        assertThat(registry.get("guard4j.events").tag("event_type", "page-served").counter().count()).isEqualTo(1);
    }

    @Test
    void numbersBecomeDistributionSummariesNamedInDotCase() {
        metrics.record(new Upload(true, 2048, 3), Severity.INFO);

        assertThat(registry.get("guard4j.event.upload.size.bytes").tag("resized", "true").summary().totalAmount())
            .isEqualTo(2048);
        assertThat(registry.get("guard4j.event.upload.pages").summary().totalAmount()).isEqualTo(3);
    }

    @Test
    void aNullMeasurementRecordsNothingAndANullTagIsNone() {
        metrics.record(new Upload(null, 10, null), Severity.INFO);

        assertThat(registry.find("guard4j.event.upload.pages").meters()).isEmpty();
        assertThat(registry.get("guard4j.event.upload.size.bytes").tag("resized", "none").summary().count()).isEqualTo(1);
    }

    @Test
    void tagsWithoutMeasurementsMakeACounterWithSnakeCaseKeys() {
        metrics.record(new Signup(Section.PROJECTS, "a@example.com"), Severity.WARN);

        assertThat(registry.get("guard4j.event.signup").tag("via_section", "projects").tag("level", "warn").counter().count())
            .isEqualTo(1);
        assertThat(registry.getMeters()).flatExtracting(m -> m.getId().getTags())
            .noneMatch(t -> t.getValue().contains("example.com"));
    }

    @Test
    void anEventWithoutAnnotationsOnlyIncrementsTheSharedCounter() {
        metrics.record(new Unannotated("/x"), Severity.INFO);

        assertThat(registry.getMeters()).extracting(m -> m.getId().getName()).containsExactly("guard4j.events");
    }

    @Test
    void anOpenTagTypeGetsNoMetersOfItsOwn() {
        metrics.record(new OpenTag("/x"), Severity.INFO);

        assertThat(registry.getMeters()).extracting(m -> m.getId().getName()).containsExactly("guard4j.events");
    }

    @Test
    void metricZeroProducesNoMeterAtAll() {
        metrics.record(new Muted(Section.BLOG), Severity.INFO);

        assertThat(registry.getMeters()).isEmpty();
    }

    @Test
    void allSeriesOfAnOwnMeterHaveTheSameTagKeys() {
        metrics.record(new PageServed(Section.BLOG, false, Duration.ofMillis(1), "/a"), Severity.INFO);
        metrics.record(new PageServed(Section.PROJECTS, true, Duration.ofMillis(1), "/b"), Severity.WARN);

        assertThat(registry.find("guard4j.event.page.served.duration").meters())
            .hasSize(2)
            .extracting(Meter::getId)
            .extracting(id -> id.getTags().stream().map(t -> t.getKey()).sorted().toList())
            .containsOnly(java.util.List.of("bot", "level", "section"));
    }

    @Test
    void ownMetersLiveInTheirOwnNamespaceAndLeaveTheSharedCounterAlone() {
        metrics.record(new Events(true), Severity.INFO);

        assertThat(registry.get("guard4j.events").counter().getId().getTags()).extracting(t -> t.getKey())
            .containsExactlyInAnyOrder("event_type", "level");
        assertThat(registry.get("guard4j.event.events").tag("flag", "true").counter().count()).isEqualTo(1);
    }

    @Test
    void twoClassesWithTheSameNameAndOtherTagKeysFailOnceAndNameBoth() {
        metrics.record(new Upload(true, 100, 1), Severity.INFO);

        assertThatThrownBy(() -> metrics.record(new UploadSize(7), Severity.INFO))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContainingAll("guard4j.event.upload.size.bytes", Upload.class.getName(), UploadSize.class.getName());
        metrics.record(new UploadSize(7), Severity.INFO);   // reported once, then only counted
        metrics.record(new Upload(true, 100, 1), Severity.INFO);

        assertThat(registry.get("guard4j.event.upload.size.bytes").summary().totalAmount()).isEqualTo(200);
        assertThat(registry.get("guard4j.events").tag("event_type", "upload-size").counter().count()).isEqualTo(2);
    }

    /** Micrometer would refuse the second type with every event, or not at all if the tag values differ. */
    @Test
    void twoClassesWithTheSameNameAndAnotherMeterTypeFailOnceAndNameBoth() {
        assertTypeConflict(new Reply(true, 1), new ReplySize(true), "guard4j.event.reply.size", "distribution summary", "counter");
        assertTypeConflict(new Fetch(true, Duration.ofMillis(1)), new FetchTime(true), "guard4j.event.fetch.time", "timer", "counter");
        assertTypeConflict(new CacheHit(Duration.ofMillis(1)), new Cache(1), "guard4j.event.cache.hit.age", "timer",
            "distribution summary");
    }

    private void assertTypeConflict(ObservableEvent first, ObservableEvent second, String meter, String... types) {
        metrics.record(first, Severity.INFO);
        assertThatThrownBy(() -> metrics.record(second, Severity.INFO))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContainingAll(meter, first.getClass().getName(), second.getClass().getName())
            .hasMessageContainingAll(types);
        metrics.record(second, Severity.INFO);   // reported once, then only counted

        assertThat(registry.find(meter).meters()).hasSize(1);
        assertThat(registry.get("guard4j.events").tag("event_type", SpringObservabilityProcessor.eventType(second))
            .counter().count()).isEqualTo(2);
    }

    @Test
    void reservedTagNamesCostTheOwnMetersAndNameClassAndComponent(CapturedOutput output) {
        metrics.record(new Bucket(Section.BLOG, true), Severity.INFO);
        metrics.record(new Share(Section.BLOG, 1), Severity.INFO);
        metrics.record(new Shadowing(true), Severity.WARN);

        assertThat(registry.getMeters()).extracting(m -> m.getId().getName()).containsOnly("guard4j.events");
        assertThat(registry.get("guard4j.events").tag("event_type", "shadowing").counter().getId().getTag("level"))
            .isEqualTo("warn");
        assertThat(output).contains(Bucket.class.getName() + ": component le ")
            .contains(Share.class.getName() + ": component quantile ")
            .contains(Shadowing.class.getName() + ": component level ");
    }

    @Test
    void keysAndNamesThatAreEqualAfterNormalisationAreInvalid() {
        metrics.record(new TwiceTheKey(true, false), Severity.INFO);
        metrics.record(new TwiceTheName(1, 2), Severity.INFO);

        assertThat(registry.getMeters()).extracting(m -> m.getId().getName()).containsOnly("guard4j.events");
    }

    @Test
    void negativeAndNonFiniteMeasurementsAreNotRecorded() {
        metrics.record(new Timed(Duration.ofMillis(-5), -5), Severity.INFO);
        metrics.record(new Timed(Duration.ofMillis(5), Double.NaN), Severity.INFO);
        metrics.record(new Timed(Duration.ofMillis(5), Double.POSITIVE_INFINITY), Severity.INFO);
        metrics.record(new Timed(Duration.ofMillis(5), 3), Severity.INFO);

        assertThat(registry.get("guard4j.event.timed.duration").timer().count()).isEqualTo(3);
        var amount = registry.get("guard4j.event.timed.amount").summary();
        assertThat(amount.count()).isEqualTo(1);
        assertThat(amount.totalAmount()).isEqualTo(3);
    }

    @Test
    void eventDataCannotChangeTheType() {
        metrics.record(new Access("read", 10), Severity.INFO);
        metrics.record(new Access("write", 20), Severity.INFO);

        assertThat(registry.get("guard4j.events").tag("event_type", "access").counter().count()).isEqualTo(2);
        assertThat(registry.get("guard4j.event.access.size").summary().totalAmount()).isEqualTo(30);
    }
}
