package dev.guard4j.spring.internal.observability;

import dev.guard4j.spring.api.EventMetrics;
import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * {@link EventMetrics} on Micrometer. Every event increments {@code guard4j.events} by
 * {@code metric()}, tagged {@code event_type} and {@code level}; there is no separate timer.
 * An event with {@code metric() <= 0} produces no meter (ADR-013).
 *
 * <p>An event with {@code @MetricTag} or {@code @Measured} components also gets meters of its own
 * under {@code guard4j.event.<event type>}, tagged with those components plus {@code level}: one
 * timer or distribution summary per measured component, or a counter if there is none. If a tag has a
 * reserved name, or another event class already uses one of the names with other tag keys, the first event
 * of the class fails and the class gets no meters of its own. Negative, non-finite and overflowing measurements are not
 * recorded (ADR-016).
 */
public class MicrometerEventMetrics implements EventMetrics {

    private static final Logger log = LoggerFactory.getLogger(MicrometerEventMetrics.class);
    /** Names a tag must not have: a fixed list of Guard4j, for every registry (ADR-016). */
    private static final Set<String> RESERVED_TAGS = Set.of("le", "quantile");
    private static final Duration MAX_DURATION = Duration.ofNanos(Long.MAX_VALUE);

    /** The event class that registered a meter name first, and its tag keys. */
    private record Owner(Class<?> event, Set<String> tagKeys) {}

    private final MeterRegistry registry;
    /** Per event class: its own meter names, or an empty list if it was refused. */
    private final Map<Class<?>, List<String>> names = new ConcurrentHashMap<>();
    /** Guarded by itself. */
    private final Map<String, Owner> owners = new HashMap<>();
    /** "class#component" of invalid measurements already warned about. */
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    public MicrometerEventMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void record(ObservableEvent event, Severity level) {
        var count = event.metric();
        if (count <= 0) {
            return;
        }
        var levelName = level.name().toLowerCase(Locale.ROOT);
        var eventType = SpringObservabilityProcessor.eventType(event);

        // Micrometer returns the existing meter for the same name and tags; no own cache needed.
        Counter.builder("guard4j.events")
            .description("Guard4j event counter")
            .tag("event_type", eventType)
            .tag("level", levelName)
            .register(registry)
            .increment(count);

        var meters = EventMeters.of(event);
        if (meters.isEmpty()) {
            return;
        }
        var names = namesOf(event.getClass(), meters, eventType);
        if (names.isEmpty()) {
            return;
        }
        var tagList = new ArrayList<Tag>(meters.tags().size() + 1);
        tagList.add(Tag.of(EventMeters.LEVEL, levelName));
        for (var tag : meters.tags()) {
            tagList.add(Tag.of(tag.key(), tag.value(event)));
        }
        var tags = Tags.of(tagList);
        if (meters.measurements().isEmpty()) {
            Counter.builder(names.getFirst()).tags(tags).register(registry).increment(count);
            return;
        }
        for (int i = 0; i < names.size(); i++) {
            var measurement = meters.measurements().get(i);
            // One failing component must not keep the others from being recorded.
            try {
                switch (measurement.value(event)) {
                    case null -> { }
                    case Duration duration when isValid(duration) ->
                        Timer.builder(names.get(i)).tags(tags).register(registry).record(duration);
                    case Number number when isValid(number.doubleValue()) ->
                        DistributionSummary.builder(names.get(i)).tags(tags).register(registry)
                            .record(number.doubleValue());
                    case Object invalid -> warnOnce(event, measurement.name(),
                        "is " + invalid + "; measurements must be non-negative, finite and, as a duration, "
                            + "at most " + MAX_DURATION);
                }
            } catch (RuntimeException e) {
                warnOnce(event, measurement.name(), "failed: " + e);
            }
        }
    }

    private static boolean isValid(double value) {
        return value >= 0 && value != Double.POSITIVE_INFINITY;
    }

    /** Micrometer records durations as long nanoseconds; anything longer than that overflows. */
    private static boolean isValid(Duration duration) {
        return !duration.isNegative() && duration.compareTo(MAX_DURATION) <= 0;
    }

    private void warnOnce(ObservableEvent event, String component, String problem) {
        if (warned.add(event.getClass().getName() + "#" + component)) {
            log.warn("Event {}: @Measured {} {}; this and later invalid values are not recorded",
                event.getClass().getName(), component, problem);
        }
    }

    /**
     * The meter names of an event class, registered with its first event. Prometheus needs the same tag
     * keys for every series of a name, so a name that another class uses with other keys is refused. So is a
     * class with a reserved tag.
     */
    private List<String> namesOf(Class<?> event, EventMeters meters, String eventType) {
        var known = names.get(event);
        if (known != null) {
            return known;
        }
        synchronized (owners) {
            known = names.get(event);
            if (known != null) {
                return known;
            }
            for (var tag : meters.tags()) {
                if (RESERVED_TAGS.contains(tag.key())) {
                    names.put(event, List.of());
                    throw new IllegalStateException("Event " + event.getName() + ": @MetricTag component "
                        + tag.accessor().getName() + " has a reserved name, one of " + RESERVED_TAGS
                        + "; the event gets no meters of its own");
                }
            }
            var own = meters.names(eventType);
            var tagKeys = meters.tags().stream().map(EventMeters.Tag::key).collect(Collectors.toSet());
            for (var name : own) {
                var owner = owners.get(name);
                if (owner != null && !owner.tagKeys().equals(tagKeys)) {
                    names.put(event, List.of());
                    throw new IllegalStateException("Meter " + name + " has the tags " + owner.tagKeys() + " in "
                        + owner.event().getName() + " but " + tagKeys + " in " + event.getName()
                        + "; the latter gets no meters of its own");
                }
            }
            own.forEach(name -> owners.putIfAbsent(name, new Owner(event, tagKeys)));
            names.put(event, own);
            return own;
        }
    }
}
