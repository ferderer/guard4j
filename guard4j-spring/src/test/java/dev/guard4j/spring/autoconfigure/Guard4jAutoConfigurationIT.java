package dev.guard4j.spring.autoconfigure;

import dev.guard4j.observability.ContextExtractor;
import dev.guard4j.spring.error.Guard4jAccessDeniedHandler;
import dev.guard4j.spring.error.Guard4jExceptionHandler;
import dev.guard4j.spring.observability.SecurityContextUserIdSource;
import dev.guard4j.spring.observability.UserIdSource;
import org.springframework.boot.test.context.FilteredClassLoader;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

/**
 * Integration tests for Guard4j auto-configuration.
 */
class Guard4jAutoConfigurationIT {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(
            Guard4jAutoConfiguration.class,
            JacksonAutoConfiguration.class,
            WebMvcAutoConfiguration.class
        ));

    @Test
    void shouldAutoConfigureGuard4jWhenEnabled() {
        contextRunner
            .withPropertyValues("guard4j.enabled=true")
            .run(context -> {
                assertThat(context).hasSingleBean(Guard4jProperties.class);
            });
    }

    /** The starter needs no Jackson mapper bean of its own (fix 3: the removed Jackson 3 writer required one). */
    @Test
    void shouldStartWithoutJacksonAutoConfiguration() {
        new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class, WebMvcAutoConfiguration.class))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(Guard4jExceptionHandler.class);
            });
    }

    @Test
    void shouldUseSpringSecurityForTheUserIdWhenPresent() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ContextExtractor.class);
            assertThat(context).getBean(UserIdSource.class).isInstanceOf(SecurityContextUserIdSource.class);
        });
    }

    @Test
    void shouldStartWithoutSpringSecurity() {
        contextRunner
            .withClassLoader(new FilteredClassLoader("org.springframework.security"))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(ContextExtractor.class);
                assertThat(context).doesNotHaveBean(UserIdSource.class);
                assertThat(context).doesNotHaveBean(Guard4jAccessDeniedHandler.class);
            });
    }

    @Test
    void shouldHandleConstraintViolationsOnlyWithBeanValidation() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(dev.guard4j.spring.error.Guard4jConstraintViolationHandler.class);
            assertThat(context.getBean(dev.guard4j.spring.error.Guard4jConstraintViolationHandler.class).getOrder())
                .isLessThan(context.getBean(Guard4jExceptionHandler.class).getOrder());
        });
        contextRunner
            .withClassLoader(new FilteredClassLoader("jakarta.validation"))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(dev.guard4j.spring.error.Guard4jConstraintViolationHandler.class);
                assertThat(context).hasSingleBean(Guard4jExceptionHandler.class);
            });
    }

    @Test
    void shouldNotAutoConfigureGuard4jWhenDisabled() {
        contextRunner
            .withPropertyValues("guard4j.enabled=false")
            .run(context -> {
                assertThat(context).doesNotHaveBean(Guard4jExceptionHandler.class);
            });
    }

    @Test
    void shouldAutoConfigureWebFeaturesWhenWebMvcPresent() {
        contextRunner
            .withPropertyValues(
                "guard4j.enabled=true",
                "guard4j.web.enabled=true"
            )
            .run(context -> {
                assertThat(context).hasSingleBean(Guard4jExceptionHandler.class);
                assertThat(context).hasSingleBean(Guard4jProperties.class);
            });
    }

    @Test
    void shouldNotAutoConfigureWebFeaturesWhenWebDisabled() {
        contextRunner
            .withPropertyValues(
                "guard4j.enabled=true",
                "guard4j.web.enabled=false"
            )
            .run(context -> {
                assertThat(context).doesNotHaveBean(Guard4jExceptionHandler.class);
            });
    }

    @Test
    void shouldUseDefaultPropertiesWhenNotSpecified() {
        contextRunner
            .run(context -> {
                Guard4jProperties properties = context.getBean(Guard4jProperties.class);
                assertThat(properties.enabled()).isTrue();
                assertThat(properties.getWebOrDefault().enabled()).isTrue();
                assertThat(properties.getWebOrDefault().handleSpringExceptions()).isTrue();
                assertThat(properties.includeStackTrace()).isFalse();
                assertThat(properties.observability().metricsEnabled()).isTrue();
            });
    }

    @Test
    void shouldApplyCustomProperties() {
        contextRunner
            .withPropertyValues(
                "guard4j.include-stack-trace=true",
                "guard4j.include-debug-info=true",
                "guard4j.observability.metrics-enabled=false",
                "guard4j.web.handle-spring-exceptions=false"
            )
            .run(context -> {
                Guard4jProperties properties = context.getBean(Guard4jProperties.class);
                assertThat(properties.includeStackTrace()).isTrue();
                assertThat(properties.includeDebugInfo()).isTrue();
                assertThat(properties.observability().metricsEnabled()).isFalse();
                assertThat(properties.getWebOrDefault().handleSpringExceptions()).isFalse();
            });
    }
}
