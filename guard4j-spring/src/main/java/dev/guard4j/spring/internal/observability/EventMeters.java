package dev.guard4j.spring.internal.observability;

import dev.guard4j.Measured;
import dev.guard4j.MetricTag;
import dev.guard4j.ObservableEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * The meters of an event class beyond the shared counter: its {@link MetricTag} and
 * {@link Measured} components (ADR-016). Read once per class. Knows nothing of Micrometer, so the
 * rules can be tested without a registry.
 */
final class EventMeters {

    private static final Logger log = LoggerFactory.getLogger(EventMeters.class);

    /** Events without annotations, and events whose annotations are invalid: no own meters. */
    static final EventMeters NONE = new EventMeters(List.of(), List.of());

    /** A tag: key in snake_case, value from the component. */
    record Tag(String key, Method accessor) {

        String value(ObservableEvent event) {
            return switch (read(accessor, event)) {
                case null -> "none";
                case Enum<?> e -> e.name().toLowerCase(Locale.ROOT);
                case Object other -> other.toString();
            };
        }
    }

    /** A measurement: meter name suffix in dot case; a timer for a {@link Duration}, otherwise a summary. */
    record Measurement(String name, Method accessor) {

        Object value(ObservableEvent event) {
            return read(accessor, event);
        }
    }

    private static final ClassValue<EventMeters> BY_CLASS = new ClassValue<>() {
        @Override
        protected EventMeters computeValue(Class<?> type) {
            return type.isRecord() ? read(type) : NONE;
        }
    };

    private final List<Tag> tags;
    private final List<Measurement> measurements;

    private EventMeters(List<Tag> tags, List<Measurement> measurements) {
        this.tags = tags;
        this.measurements = measurements;
    }

    static EventMeters of(ObservableEvent event) {
        return BY_CLASS.get(event.getClass());
    }

    List<Tag> tags() {
        return tags;
    }

    List<Measurement> measurements() {
        return measurements;
    }

    boolean isEmpty() {
        return tags.isEmpty() && measurements.isEmpty();
    }

    /**
     * The meter names of the event, in its own namespace {@code guard4j.event.}, which the shared
     * {@code guard4j.events} and {@code guard4j.http.errors} cannot enter: {@code guard4j.event.page.served}
     * for the counter, or {@code guard4j.event.page.served.<measurement>}, in measurement order.
     */
    List<String> names(String eventType) {
        var base = "guard4j.event." + eventType.replace('-', '.');
        return measurements.isEmpty() ? List.of(base)
            : measurements.stream().map(m -> base + "." + m.name()).toList();
    }

    /** The tag key of the severity. */
    static final String LEVEL = "level";

    /** Names a tag must not have: a fixed list of Guard4j, for every registry (ADR-016). */
    private static final List<String> RESERVED_TAGS = List.of(LEVEL, "le", "quantile");

    private static EventMeters read(Class<?> type) {
        var tags = new ArrayList<Tag>();
        var measurements = new ArrayList<Measurement>();
        // Prometheus form of tag keys and meter names: fooBar and foo_bar are the same there.
        var keys = new HashSet<String>();
        var names = new HashSet<String>();
        for (var component : type.getRecordComponents()) {
            boolean tag = component.isAnnotationPresent(MetricTag.class);
            boolean measured = component.isAnnotationPresent(Measured.class);
            if (!tag && !measured) {
                continue;
            }
            var problem = tag && measured ? "is both @MetricTag and @Measured"
                : tag && !isTagType(component.getType()) ? "is @MetricTag but neither an enum nor a boolean"
                : measured && !isMeasuredType(component.getType()) ? "is @Measured but neither a Duration nor a number"
                : !component.getAccessor().trySetAccessible() ? "cannot be read"
                : tag && RESERVED_TAGS.contains(words(component, "_")) ? "is a @MetricTag with a reserved name, one of "
                    + RESERVED_TAGS
                : tag && !keys.add(words(component, "_")) ? "repeats the tag key " + words(component, "_")
                : measured && !names.add(words(component, "_")) ? "repeats the meter name " + words(component, ".")
                : null;
            if (problem != null) {
                log.warn("Event {}: component {} ({}) {}; the event gets no meters of its own",
                    type.getName(), component.getName(), component.getType().getName(), problem);
                return NONE;
            }
            if (tag) {
                tags.add(new Tag(words(component, "_"), component.getAccessor()));
            } else {
                measurements.add(new Measurement(words(component, "."), component.getAccessor()));
            }
        }
        return new EventMeters(List.copyOf(tags), List.copyOf(measurements));
    }

    private static boolean isTagType(Class<?> type) {
        return type.isEnum() || type == boolean.class || type == Boolean.class;
    }

    private static boolean isMeasuredType(Class<?> type) {
        return type == Duration.class || Number.class.isAssignableFrom(type)
            || type.isPrimitive() && type != boolean.class && type != char.class;
    }

    /** {@code responseSize} → {@code response_size} or {@code response.size}. */
    private static String words(RecordComponent component, String separator) {
        return component.getName().replaceAll("([a-z0-9])([A-Z])", "$1" + separator + "$2").toLowerCase(Locale.ROOT);
    }

    private static Object read(Method accessor, ObservableEvent event) {
        try {
            return accessor.invoke(event);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("Cannot read " + accessor, e);
        }
    }
}
