package dev.guard4j.spring.error;

import dev.guard4j.Guard4jError;
import dev.guard4j.error.Severable;
import dev.guard4j.error.Severity;

import java.util.Map;

/**
 * The effective severity of an error: {@code guard4j.level-overrides.<ERROR_NAME>} if set,
 * otherwise {@link Severable#severity()}, otherwise {@link Severity#ERROR}.
 *
 * <p>An override changes only the log line of the error (ADR-014).
 */
public record SeverityOverrides(Map<String, Severity> byErrorName) {

    public static final SeverityOverrides NONE = new SeverityOverrides(Map.of());

    public SeverityOverrides {
        byErrorName = byErrorName == null ? Map.of() : Map.copyOf(byErrorName);
    }

    public Severity severityOf(Guard4jError error) {
        var override = byErrorName.get(error.name());
        if (override != null) {
            return override;
        }
        return error instanceof Severable s ? s.severity() : Severity.ERROR;
    }
}
