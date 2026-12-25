package dev.guard4j.spring.autoconfigure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The defaults of {@link Guard4jProperties}, bound as Spring Boot binds them. */
class Guard4jPropertiesTest {

    static Guard4jProperties bind(Map<String, String> properties) {
        return new Binder(new MapConfigurationPropertySource(properties)).bindOrCreate("guard4j", Guard4jProperties.class);
    }

    private static void assertDefaults(Guard4jProperties properties) {
        assertThat(properties.enabled()).isTrue();
        assertThat(properties.includeDebugInfo()).isFalse();
        assertThat(properties.includeStackTrace()).isFalse();
        assertThat(properties.levelOverrides()).isEmpty();
        assertThat(properties.observability().enabled()).isTrue();
        assertThat(properties.observability().context().enabled()).isTrue();
        assertThat(properties.observability().context().customFields()).isEmpty();
        assertThat(properties.web().enabled()).isTrue();
        assertThat(properties.web().handleSpringExceptions()).isTrue();
        assertThat(properties.web().handlerOrder()).isEqualTo(-100);
    }

    @Test
    void withoutAnyPropertyTheDefaultsApply() {
        assertDefaults(bind(Map.of()));
    }

    /** One property of a group must not cost the others their defaults. */
    @ParameterizedTest
    @ValueSource(strings = {"enabled", "web.enabled", "observability.enabled", "observability.context.enabled"})
    void onePropertyKeepsTheOtherDefaults(String property) {
        assertDefaults(bind(Map.of("guard4j." + property, "true")));
    }
}
