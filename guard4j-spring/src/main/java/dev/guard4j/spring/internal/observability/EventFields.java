package dev.guard4j.spring.internal.observability;

import dev.guard4j.ObservableEvent;

import java.lang.reflect.InvocationTargetException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The fields of a business event: the components of a record event, in declaration order
 * (ADR-013: events are records with typed fields). Other events have no fields. The accessors
 * are looked up once per event class. A {@link Duration} is given in milliseconds with its unit,
 * {@code 71.993ms}, not as ISO 8601 {@code PT0.0719925S} (ADR-017).
 */
final class EventFields {

    private record Field(String name, String mdcKey, Method accessor) {}

    private static final ClassValue<List<Field>> FIELDS = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            if (!type.isRecord()) {
                return List.of();
            }
            return Arrays.stream(type.getRecordComponents())
                .map(RecordComponent::getAccessor)
                .filter(accessor -> accessor.trySetAccessible())
                .map(accessor -> new Field(accessor.getName(), "guard4j.event.data." + accessor.getName(), accessor))
                .toList();
        }
    };

    private EventFields() {
    }

    /** Milliseconds, at most three decimals (microseconds), trailing zeros removed: 71.993ms, 2ms. */
    static String millis(Duration duration) {
        try {
            return BigDecimal.valueOf(duration.toNanos(), 6).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()
                .toPlainString() + "ms";
        } catch (ArithmeticException tooLong) {
            return duration.toString();
        }
    }

    static Map<String, Object> of(ObservableEvent event) {
        var fields = new LinkedHashMap<String, Object>();
        for (var field : FIELDS.get(event.getClass())) {
            try {
                var value = field.accessor().invoke(event);
                fields.put(field.name(), value instanceof Duration duration ? millis(duration) : value);
            } catch (IllegalAccessException | InvocationTargetException e) {
                fields.put(field.name(), "<unreadable>");
            }
        }
        return fields;
    }

    /** Adds the values that {@link #of} returned for the event to the MDC entries of its log line. */
    static void addMdcEntries(ObservableEvent event, Map<String, Object> values, Map<String, String> entries) {
        for (var field : FIELDS.get(event.getClass())) {
            var value = values.get(field.name());
            entries.put(field.mdcKey(), value == null ? null : String.valueOf(value));
        }
    }
}
