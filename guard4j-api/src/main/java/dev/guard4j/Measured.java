package dev.guard4j;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a record component of an {@link ObservableEvent} as a measurement: a
 * {@link java.time.Duration} becomes a timer, a number a distribution summary, each named
 * {@code <prefix>.event.<event type>.<component>} and tagged with the event's {@link MetricTag}s.
 * Values must be non-negative and finite: {@code null} records nothing, and a negative, NaN or
 * infinite value, or a duration longer than {@code Long.MAX_VALUE} nanoseconds, is not recorded
 * either (ADR-016).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.RECORD_COMPONENT)
public @interface Measured {
}
