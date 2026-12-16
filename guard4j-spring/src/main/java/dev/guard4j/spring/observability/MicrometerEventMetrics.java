package dev.guard4j.spring.observability;

import dev.guard4j.ObservableEvent;
import dev.guard4j.error.Severity;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link EventMetrics} on Micrometer. Every event increments {@code <prefix>.events} by
 * {@code metric()}, tagged {@code event_type} and {@code level}; there is no separate timer.
 * An event with {@code metric() <= 0} produces no meter (ADR-013).
 *
 * <p>An event with {@code @MetricTag} or {@code @Measured} components also gets meters of its own
 * under {@code <prefix>.event.<event type>}, tagged with those components plus {@code level}: one
 * timer or distribution summary per measured component, or a counter if there is none. The meters
 * belong to the event class. Names and labels are checked as each exporting
 * registry exports them (its naming convention): a name that collides with another meter of the same
 * event or of another one, or a tag that becomes a reserved or repeated label, gives the event no
 * meters of its own. The check sees the registries attached when the event is first recorded and
 * Guard4j's own tags; common tags, meter filters and registries added later are not checked.
 * Negative, non-finite and overflowing measurements are not recorded (ADR-016).
 */
public class MicrometerEventMetrics implements EventMetrics {

    private static final Logger log = LoggerFactory.getLogger(MicrometerEventMetrics.class);
    /** Labels Prometheus adds itself: {@code le} to histograms, {@code quantile} to summaries. */
    private static final Set<String> RESERVED_LABELS = Set.of("le", "quantile");
    private static final Duration MAX_DURATION = Duration.ofNanos(Long.MAX_VALUE);

    /** A name in one registry's export; registries compare by identity, each exports on its own. */
    private record Exported(MeterRegistry registry, String name) {}

    private final MeterRegistry registry;
    private final String prefix;
    private final String eventCounter;
    /** Per owner: its own meter names, or an empty list if they collide. */
    private final Map<Class<?>, List<String>> claims = new ConcurrentHashMap<>();
    /** Exported name (family or sample, per registry) → its owner. Guarded by itself. */
    private final Map<Exported, Class<?>> owners = new HashMap<>();
    /** "class#component" of invalid measurements already warned about. */
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    public MicrometerEventMetrics(MeterRegistry registry, String prefix) {
        this.registry = registry;
        this.prefix = prefix;
        this.eventCounter = prefix + ".events";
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
        Counter.builder(eventCounter)
            .description("Guard4j event counter")
            .tag("event_type", eventType)
            .tag("level", levelName)
            .register(registry)
            .increment(count);

        var meters = EventMeters.of(event);
        if (meters.isEmpty()) {
            return;
        }
        var names = claims.computeIfAbsent(event.getClass(),
            owner -> claim(owner, meters, meters.names(prefix, eventType)));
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
     * The names, if in every exporting registry what they export as collides neither with each other
     * nor with another owner's meters, and no tag becomes a reserved or repeated label; otherwise none.
     * Once per owner, against the registries attached at that moment, with Guard4j's own tags only:
     * common tags, meter filters and registries added later are the application's (ADR-016).
     */
    private List<String> claim(Class<?> owner, EventMeters meters, List<String> names) {
        var keys = new ArrayList<String>(List.of(EventMeters.LEVEL));
        meters.tags().forEach(tag -> keys.add(tag.key()));
        var exported = new HashSet<Exported>();
        for (var exporter : exporters(registry)) {
            var convention = exporter.config().namingConvention();
            var labels = new HashSet<String>();
            for (var key : keys) {
                var label = convention.tagKey(key);
                if (RESERVED_LABELS.contains(label) || !labels.add(label)) {
                    return reject(owner, "tag " + key + " exports as label " + label
                        + ", which is reserved (" + RESERVED_LABELS + ", level) or repeated");
                }
            }
            for (int i = 0; i < names.size(); i++) {
                var type = meters.measurements().isEmpty() ? Meter.Type.COUNTER
                    : meters.measurements().get(i).duration() ? Meter.Type.TIMER : Meter.Type.DISTRIBUTION_SUMMARY;
                for (var name : exported(exporter, names.get(i), type)) {
                    if (!exported.add(name)) {
                        return reject(owner, "two of its meters export as " + name.name());
                    }
                }
            }
        }
        synchronized (owners) {
            for (var name : exported) {
                var other = owners.get(name);
                if (other != null && !other.equals(owner)) {
                    return reject(owner, "meter " + name.name() + " is already exported by event "
                        + other.getName());
                }
            }
            exported.forEach(name -> owners.put(name, owner));
        }
        return names;
    }

    private static List<String> reject(Class<?> owner, String problem) {
        log.warn("Event {}: {}; the event gets no meters of its own", owner.getName(), problem);
        return List.of();
    }

    /** The registries that export: the children of a composite, each with its own names. */
    private static List<MeterRegistry> exporters(MeterRegistry registry) {
        if (registry instanceof CompositeMeterRegistry composite) {
            return composite.getRegistries().stream().flatMap(child -> exporters(child).stream()).toList();
        }
        return List.of(registry);
    }

    /**
     * The names a meter occupies in one registry's export, from that registry's naming convention
     * (so the order of unit and suffix rules is the exporter's): the family, plus conservatively every
     * sample and companion name a scrape can contain.
     */
    private static List<Exported> exported(MeterRegistry exporter, String meterName, Meter.Type type) {
        var family = exporter.config().namingConvention().name(meterName, type);
        var suffixes = type == Meter.Type.COUNTER ? List.of("", "_total")
            : List.of("", "_count", "_sum", "_bucket", "_max");
        return suffixes.stream().map(suffix -> new Exported(exporter, family + suffix)).toList();
    }
}
