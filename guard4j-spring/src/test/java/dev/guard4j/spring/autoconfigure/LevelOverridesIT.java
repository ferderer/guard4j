package dev.guard4j.spring.autoconfigure;

import dev.guard4j.error.Severity;
import dev.guard4j.spring.error.SeverityOverrides;
import dev.guard4j.spring.error.SpringError;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code guard4j.level-overrides.<ERROR_NAME>} changes the severity used for logging (fix 9).
 */
class LevelOverridesIT {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class));

    @Test
    void overrideChangesTheSeverity() {
        contextRunner
            .withPropertyValues("guard4j.level-overrides.ENDPOINT_NOT_FOUND=warn")
            .run(context -> {
                assertThat(context.getBean(SeverityOverrides.class).severityOf(SpringError.ENDPOINT_NOT_FOUND))
                    .isEqualTo(Severity.WARN);
                assertThat(context.getBean(SeverityOverrides.class).severityOf(SpringError.NOT_ACCEPTABLE))
                    .isEqualTo(Severity.INFO);
            });
    }

    @Test
    void invalidSeverityFailsAtStartup() {
        contextRunner
            .withPropertyValues("guard4j.level-overrides.ENDPOINT_NOT_FOUND=LOUD")
            .run(context -> assertThat(context).hasFailed());
    }
}
