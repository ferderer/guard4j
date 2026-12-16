package dev.guard4j.spring.autoconfigure;

import dev.guard4j.Guard4j;
import dev.guard4j.ObservableEvent;
import dev.guard4j.observability.ContextExtractor;
import dev.guard4j.observability.ObservabilityProcessor;
import dev.guard4j.spring.api.ErrorResolver;
import dev.guard4j.spring.observability.SpringObservabilityProcessor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import java.util.ArrayList;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Properties and replacement beans reach the observability beans, also without a web stack. */
class ObservabilityWiringTest {

    record Ping() implements ObservableEvent {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class));

    @Test
    void contextPropertiesAreBound() {
        runner.withPropertyValues(
                "guard4j.observability.context.include-user-id=false",
                "guard4j.observability.context.custom-fields[0].name=tenant",
                "guard4j.observability.context.custom-fields[0].source=mdc",
                "guard4j.observability.context.custom-fields[0].key=tenantKey")
            .run(context -> {
                MDC.put("userId", "jane");
                MDC.put("traceId", "t-1");
                MDC.put("tenantKey", "acme");
                try {
                    assertThat(context.getBean(ContextExtractor.class).extractContext())
                        .containsExactlyInAnyOrderEntriesOf(Map.of("traceId", "t-1", "tenant", "acme"));
                } finally {
                    MDC.clear();
                }
            });
    }

    @Test
    void theContextFiltersFollowTheContextSwitch() {
        var web = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class));

        web.run(context -> assertThat(context).hasBean("guard4jContextFilter").hasBean("guard4jUserContextFilter"));
        for (var off : new String[] {"guard4j.observability.context.enabled=false", "guard4j.observability.enabled=false"}) {
            web.withPropertyValues(off)
                .run(context -> assertThat(context)
                    .doesNotHaveBean("guard4jContextFilter").doesNotHaveBean("guard4jUserContextFilter"));
        }
    }

    /** ErrorController comes from spring-boot-webmvc, the error page types from spring-boot itself. */
    @ParameterizedTest
    @ValueSource(strings = {
        "org.springframework.boot.webmvc",
        "org.springframework.boot.web.error.ErrorPage",
        "org.springframework.boot.web.error.ErrorPageRegistrar"
    })
    void webHandlingBacksOffWithoutTheTypesOfItsBeans(String missing) {
        new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class))
            .withClassLoader(new FilteredClassLoader(missing))
            .run(context -> assertThat(context).hasNotFailed()
                .doesNotHaveBean(ErrorResolver.class)
                .doesNotHaveBean("guard4jErrorController")
                .doesNotHaveBean("guard4jExceptionHandler")
                .doesNotHaveBean("guard4jErrorPageRegistrar")
                .hasSingleBean(SpringObservabilityProcessor.class));
    }

    @Test
    void theContextFiltersBackOffWithoutFilterRegistrationBean() {
        new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(Guard4jAutoConfiguration.class))
            .withClassLoader(new FilteredClassLoader("org.springframework.boot.web.servlet.FilterRegistrationBean"))
            .run(context -> assertThat(context).hasNotFailed()
                .doesNotHaveBean("guard4jContextFilter")
                .doesNotHaveBean("guard4jUserContextFilter")
                .hasBean("guard4jErrorController"));
    }

    @Test
    void anApplicationsOwnProcessorReceivesTheEvents() {
        var received = new ArrayList<ObservableEvent>();
        ObservabilityProcessor own = (event, severity, loggerName) -> received.add(event);

        runner.withBean(ObservabilityProcessor.class, () -> own).run(context -> {
            assertThat(context).doesNotHaveBean(SpringObservabilityProcessor.class);
            Guard4j.getEmitter(ObservabilityWiringTest.class).info(new Ping());
            assertThat(received).containsExactly(new Ping());
        });
    }

    @Test
    void closedAndDisabledContextsDropEvents() {
        var received = new ArrayList<ObservableEvent>();
        var emitter = Guard4j.getEmitter(getClass());
        var configured = runner.withBean(ObservabilityProcessor.class, () -> (event, level, name) -> received.add(event));
        configured.run(context -> emitter.info(new Ping()));
        emitter.info(new Ping());
        configured.withPropertyValues("guard4j.enabled=false").run(context -> emitter.info(new Ping()));
        configured.withPropertyValues("guard4j.observability.enabled=false").run(context -> emitter.info(new Ping()));
        assertThat(received).containsExactly(new Ping());
    }

    @Test
    void closingTheOwnerDoesNotReactivateAnOlderContext() {
        var received = new ArrayList<String>();
        var emitter = Guard4j.getEmitter(getClass());
        runner.withBean(ObservabilityProcessor.class, () -> (event, level, name) -> received.add("A")).run(a -> {
            emitter.info(new Ping());
            runner.withBean(ObservabilityProcessor.class, () -> (event, level, name) -> received.add("B"))
                .run(b -> emitter.info(new Ping()));
            emitter.info(new Ping());
        });
        assertThat(received).containsExactly("A", "B");
    }

    @Test
    void closingAnOlderContextCannotClearANewerRegistrationOfTheSameProcessor() {
        var received = new ArrayList<ObservableEvent>();
        ObservabilityProcessor shared = (event, level, name) -> received.add(event);
        var configured = runner.withBean(ObservabilityProcessor.class, () -> shared);
        configured.run(a -> configured.run(b -> {
            a.close();
            Guard4j.getEmitter(getClass()).info(new Ping());
        }));
        assertThat(received).containsExactly(new Ping());
    }

    @Test
    void startsWithoutAWebStack() {
        runner.withClassLoader(new FilteredClassLoader("jakarta.servlet", "org.springframework.web"))
            .run(context -> {
                assertThat(context).hasNotFailed().hasSingleBean(SpringObservabilityProcessor.class);
                MDC.put("traceId", "t-1");
                try {
                    assertThat(context.getBean(ContextExtractor.class).extractContext()).containsEntry("traceId", "t-1");
                } finally {
                    MDC.clear();
                }
            });
    }
}
