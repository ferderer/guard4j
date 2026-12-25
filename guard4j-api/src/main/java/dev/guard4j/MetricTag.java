package dev.guard4j;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a record component of an {@link ObservableEvent} as a metric tag. Allowed types are enums
 * and {@code boolean}/{@code Boolean}: their values are known at compile time, so a tag cannot
 * multiply the series without bound. IDs, paths and other open values stay unannotated; they
 * are logged, not counted. The key is the component name in snake_case; {@code level} is reserved
 * for the severity, {@code le} and {@code quantile} are reserved for registries.
 *
 * <p>An event with a tag or a {@link Measured} component gets meters of its own under {@code guard4j.event.},
 * named after the event class (ADR-016).
 *
 * <pre>{@code
 * record PageServed(@MetricTag Section section, @MetricTag boolean bot,
 *                   @Measured Duration duration, String path) implements ObservableEvent {}
 * }</pre>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.RECORD_COMPONENT)
public @interface MetricTag {
}
