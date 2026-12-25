package dev.guard4j.spring.autoconfigure;

import dev.guard4j.emitter.Emitter;
import dev.guard4j.observability.ContextExtractor;
import dev.guard4j.observability.ObservabilityProcessor;
import dev.guard4j.spring.api.EventMetrics;
import dev.guard4j.spring.api.UserIdSource;
import dev.guard4j.spring.internal.observability.ContextMdcFilter;
import dev.guard4j.spring.internal.observability.MicrometerEventMetrics;
import dev.guard4j.spring.internal.observability.SecurityContextUserIdSource;
import dev.guard4j.spring.internal.observability.SpringContextExtractor;
import dev.guard4j.spring.internal.observability.SpringObservabilityProcessor;
import jakarta.servlet.DispatcherType;
import java.util.Map;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;

/**
 * Main auto-configuration for Guard4j Spring Boot integration.
 *
 * <p>Activates when {@code guard4j.enabled=true} (default).
 * Imports {@link Guard4jWebAutoConfiguration} for web exception handling.
 *
 * <p>Runs before Boot's {@code ErrorMvcAutoConfiguration}: its {@code BasicErrorController}
 * is only created when no {@code ErrorController} bean exists, and {@code Guard4jErrorController}
 * is one. So the application needs no exclude (ADR-007).
 *
 * <p>Runs after Boot's metrics auto-configuration, so the {@code MeterRegistry} that Actuator
 * creates exists when the conditions
 * {@code @ConditionalOnBean(type = "io.micrometer.core.instrument.MeterRegistry")} are evaluated.
 */
@AutoConfiguration(
    beforeName = "org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration",
    afterName = {
        "org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration",
        "org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration"
    })
@ConditionalOnProperty(name = "guard4j.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(Guard4jProperties.class)
@Import(Guard4jWebAutoConfiguration.class)
public class Guard4jAutoConfiguration {

    /** Everything that serves events and the request context. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "guard4j.observability.enabled", havingValue = "true", matchIfMissing = true)
    static class ObservabilityConfiguration {

        @Bean
        @ConditionalOnMissingBean(ContextExtractor.class)
        @ConditionalOnProperty(name = "guard4j.observability.context.enabled",
                               havingValue = "true", matchIfMissing = true)
        ContextExtractor contextExtractor(Guard4jProperties properties, ObjectProvider<UserIdSource> userIdSource) {
            return new SpringContextExtractor(properties.observability().context(),
                userIdSource.getIfAvailable(() -> UserIdSource.NONE));
        }

        /**
         * The default processor: logging needs only SLF4J. Metrics come from the {@link EventMetrics}
         * bean, if there is one. An application's own {@link ObservabilityProcessor} bean replaces it.
         */
        @Bean
        @ConditionalOnMissingBean(ObservabilityProcessor.class)
        SpringObservabilityProcessor springObservabilityProcessor(
                ObjectProvider<EventMetrics> eventMetrics,
                ObjectProvider<ContextExtractor> contextExtractor) {

            return new SpringObservabilityProcessor(
                eventMetrics.getIfAvailable(() -> EventMetrics.NONE),
                contextExtractor.getIfAvailable(() -> Map::of));
        }

        /** Connects the emitters to the processor bean, whichever it is. */
        @Bean
        DisposableBean guard4jEmitterRegistration(ObservabilityProcessor processor) {
            return Emitter.register(processor)::close;
        }

        /** Only loaded with Micrometer on the classpath. */
        @Configuration(proxyBeanMethods = false)
        @ConditionalOnClass(name = "io.micrometer.core.instrument.MeterRegistry")
        @ConditionalOnBean(type = "io.micrometer.core.instrument.MeterRegistry")
        static class EventMetricsConfiguration {

            @Bean
            @ConditionalOnMissingBean(EventMetrics.class)
            EventMetrics micrometerEventMetrics(io.micrometer.core.instrument.MeterRegistry registry) {
                return new MicrometerEventMetrics(registry);
            }
        }

        /** Only loaded with Spring Security on the classpath (ADR-010). */
        @Configuration(proxyBeanMethods = false)
        @ConditionalOnClass(name = "org.springframework.security.core.context.SecurityContextHolder")
        static class SpringSecurityUserIdConfiguration {

            @Bean
            @ConditionalOnMissingBean(UserIdSource.class)
            UserIdSource securityContextUserIdSource() {
                return new SecurityContextUserIdSource();
            }
        }

        /**
         * Request context in the MDC of a servlet web application;
         * {@code guard4j.observability.context.enabled=false} switches it off.
         */
        @Configuration(proxyBeanMethods = false)
        @ConditionalOnClass(name = {
            "jakarta.servlet.Filter",
            "org.springframework.web.context.request.ServletRequestAttributes",
            "org.springframework.boot.web.servlet.FilterRegistrationBean"
        })
        @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
        @ConditionalOnProperty(name = "guard4j.observability.context.enabled", havingValue = "true", matchIfMissing = true)
        static class ContextFilterConfiguration {

            // Right after Boot's observation filter (HIGHEST_PRECEDENCE + 1), which puts the trace into the MDC.
            @Bean
            FilterRegistrationBean<ContextMdcFilter> guard4jContextFilter(ContextExtractor extractor) {
                return registration(new ContextMdcFilter(extractor), Ordered.HIGHEST_PRECEDENCE + 10);
            }

            // After the security filters: the user is known now.
            @Bean
            FilterRegistrationBean<ContextMdcFilter> guard4jUserContextFilter(ContextExtractor extractor) {
                return registration(ContextMdcFilter.userOnly(extractor), Ordered.LOWEST_PRECEDENCE);
            }

            private static FilterRegistrationBean<ContextMdcFilter> registration(ContextMdcFilter filter, int order) {
                var registration = new FilterRegistrationBean<>(filter);
                registration.setOrder(order);
                registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ASYNC, DispatcherType.ERROR);
                return registration;
            }
        }
    }
}
