package dev.guard4j.spring.internal.observability;

import dev.guard4j.error.Severity;
import dev.guard4j.observability.ContextExtractor;
import dev.guard4j.ObservableEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for SpringObservabilityProcessor with the new Emitter pattern.
 */
class SpringObservabilityProcessorTest {

    private MeterRegistry meterRegistry;
    private SpringObservabilityProcessor processor;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        
        processor = processorFor(Map::of);
    }

    @Test
    void shouldProcessEventWithMetricsAndLogging() {
        // Given
        ObservableEvent event = new TestEvent(1);

        // When
        processor.process(event, Severity.ERROR, "com.example.TestService");

        // Then
        Counter counter = meterRegistry.find("guard4j.events").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);

        assertThat(meterRegistry.find("guard4j.errors").meter()).isNull(); // no timer: the counter has the level tag
    }

    @Test
    void shouldUseEventMetricValue() {
        // Given
        ObservableEvent event = new TestEvent(5);

        // When
        processor.process(event, Severity.INFO, "com.example.TestService");

        // Then
        Counter counter = meterRegistry.find("guard4j.events").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(5.0); // Should use event.metric() value
    }

    @Test
    void shouldRegisterNoMeterForMetricZeroOrNegative() {
        processor.process(new TestEvent(0), Severity.ERROR, "com.example.TestService");
        processor.process(new TestEvent(-3), Severity.ERROR, "com.example.TestService");

        assertThat(meterRegistry.getMeters()).isEmpty();
    }

    @Test
    void shouldHandleMdcContext() {
        // Given
        ObservableEvent event = new TestEvent(1);
        MDC.clear(); // Ensure clean state

        // When
        processor.process(event, Severity.INFO, "com.example.TestService");

        // Then - MDC should be cleaned up after processing
        assertThat(MDC.get("guard4j.event.type")).isNull();
    }

    @Test
    void shouldCountInfoEvent() {
        // Given
        ObservableEvent event = new TestEvent(1);

        // When
        processor.process(event, Severity.INFO, "com.example.TestService");

        // Then
        Counter counter = meterRegistry.find("guard4j.events").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);

        assertThat(meterRegistry.find("guard4j.errors").meter()).isNull();
    }

    @Test
    void shouldCountWarnEventWithoutTimer() {
        // Given
        ObservableEvent event = new TestEvent(1);

        // When
        processor.process(event, Severity.WARN, "com.example.TestService");

        // Then
        Counter counter = meterRegistry.find("guard4j.events").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);

        assertThat(meterRegistry.find("guard4j.errors").meter()).isNull(); // no timer: the counter has the level tag
    }

    @Test
    void shouldCountFatalEventWithoutTimer() {
        // Given
        ObservableEvent event = new TestEvent(1);

        // When
        processor.process(event, Severity.FATAL, "com.example.TestService");

        // Then
        Counter counter = meterRegistry.find("guard4j.events").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);

        assertThat(meterRegistry.find("guard4j.errors").meter()).isNull(); // no timer: the counter has the level tag
    }

    @Test
    void shouldTagMetricsWithEventTypeAndLevel() {
        // Given
        ObservableEvent event = new TestEvent(1);

        // When
        processor.process(event, Severity.WARN, "com.example.BusinessService");

        // Then
        Counter counter = meterRegistry.find("guard4j.events")
            .tag("event_type", "test-event")
            .tag("level", "warn")
            .counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);
    }

    record PaymentProcessed(String paymentId, java.math.BigDecimal amount) implements ObservableEvent {}

    /** Review 2, finding 3: the fields of a record event are logged, in the message and in the MDC. */
    @Test
    void shouldLogTheFieldsOfARecordEvent() {
        var events = captureLogs("com.example.PaymentService", () -> processor.process(
            new PaymentProcessed("P-1", new java.math.BigDecimal("12.50")), Severity.INFO, "com.example.PaymentService"));

        assertThat(events).singleElement().satisfies(e -> {
            assertThat(e.getFormattedMessage()).isEqualTo("Guard4j event: payment-processed {paymentId=P-1, amount=12.50}");
            assertThat(e.getMDCPropertyMap())
                .containsEntry("guard4j.event.data.paymentId", "P-1")
                .containsEntry("guard4j.event.data.amount", "12.50");
        });
        assertThat(MDC.get("guard4j.event.data.paymentId")).isNull();
    }

    record PageServed(java.time.Duration duration) implements ObservableEvent {}

    /** ADR-017: durations in milliseconds with their unit, in the message and in the MDC. */
    @Test
    void shouldLogDurationsInMilliseconds() {
        var events = captureLogs("com.example.Pages", () -> processor.process(
            new PageServed(java.time.Duration.ofNanos(71_992_500)), Severity.INFO, "com.example.Pages"));

        assertThat(events).singleElement().satisfies(e -> {
            assertThat(e.getFormattedMessage()).isEqualTo("Guard4j event: page-served {duration=71.993ms}");
            assertThat(e.getMDCPropertyMap()).containsEntry("guard4j.event.data.duration", "71.993ms");
        });
    }

    @Test
    void shouldFormatDurationsInMillisecondsWithAtMostThreeDecimals() {
        assertThat(EventFields.millis(java.time.Duration.ofMillis(2))).isEqualTo("2ms");
        assertThat(EventFields.millis(java.time.Duration.ofNanos(237_856_201))).isEqualTo("237.856ms");
        assertThat(EventFields.millis(java.time.Duration.ofSeconds(90))).isEqualTo("90000ms");
        assertThat(EventFields.millis(java.time.Duration.ZERO)).isEqualTo("0ms");
        assertThat(EventFields.millis(java.time.Duration.ofSeconds(Long.MAX_VALUE))).startsWith("PT");
    }

    @Test
    void shouldLogTheEventTypeOnlyForEventsThatAreNoRecords() {
        var events = captureLogs("com.example.TestService", () -> processor.process(
            new TestEvent(1), Severity.INFO, "com.example.TestService"));

        assertThat(events).singleElement()
            .satisfies(e -> assertThat(e.getFormattedMessage()).isEqualTo("Guard4j event: test-event {metric=1}"));
    }

    private static java.util.List<ILoggingEvent> captureLogs(String loggerName, Runnable action) {
        var logger = (Logger) LoggerFactory.getLogger(loggerName);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            action.run();
        } finally {
            logger.detachAppender(appender);
        }
        return appender.list;
    }

    /** Review 2, finding 7: values that were in the MDC before are restored, the context is read once. */
    @Test
    void shouldRestorePreviousMdcValuesAndReadTheContextOnce() {
        var extractor = org.mockito.Mockito.mock(ContextExtractor.class);
        org.mockito.Mockito.when(extractor.extractContext()).thenReturn(Map.of("traceId", "event-trace"));
        processor = processorFor(extractor);
        MDC.put("traceId", "outer-trace");
        MDC.put("guard4j.event.type", "outer-type");
        try {
            processor.process(new TestEvent(1), Severity.INFO, "com.example.TestService");

            assertThat(MDC.get("traceId")).isEqualTo("outer-trace");
            assertThat(MDC.get("guard4j.event.type")).isEqualTo("outer-type");
                org.mockito.Mockito.verify(extractor, org.mockito.Mockito.times(1)).extractContext();
        } finally {
            MDC.clear();
        }
    }

    @Test
    void shouldNotExtractContextForALineNobodyWrites() {
        var extractor = org.mockito.Mockito.mock(ContextExtractor.class);
        processor = processorFor(extractor);
        ((Logger) LoggerFactory.getLogger("com.example.QuietService")).setLevel(ch.qos.logback.classic.Level.WARN);

        processor.process(new TestEvent(1), Severity.INFO, "com.example.QuietService");

        org.mockito.Mockito.verifyNoInteractions(extractor);
    }

    /** ADR-016: a failure in metrics never prevents the log line. */
    @Test
    void shouldLogTheEventWhenMetricsFail() {
        var failing = new SpringObservabilityProcessor((event, level) -> {
            throw new IllegalStateException("registry down");
        }, Map::of);

        var events = captureLogs("com.example.TestService", () -> failing.process(
            new TestEvent(1), Severity.INFO, "com.example.TestService"));

        assertThat(events).singleElement()
            .satisfies(e -> assertThat(e.getFormattedMessage()).isEqualTo("Guard4j event: test-event {metric=1}"));
    }

    @Test
    void shouldUseTheMdcBehindTheFiltersAndExtractElsewhere() throws Exception {
        var extractor = org.mockito.Mockito.mock(ContextExtractor.class);
        processor = processorFor(extractor);
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        var attributes = new org.springframework.web.context.request.ServletRequestAttributes(request);
        Runnable emit = () -> processor.process(new TestEvent(1), Severity.INFO, "com.example.TestService");
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(attributes);
        try {
            // Behind the first filter only, as in the security filter chain: the user may still be missing.
            new ContextMdcFilter(Map::of).doFilter(request, response, (req, res) -> emit.run());
            org.mockito.Mockito.verify(extractor).extractContext();

            org.mockito.Mockito.clearInvocations(extractor);
            ContextMdcFilter.userOnly(Map::of).doFilter(request, response, (req, res) -> {
                emit.run();
                org.mockito.Mockito.verifyNoInteractions(extractor);
                // Async work that was handed the request attributes has no MDC of the request.
                java.util.concurrent.CompletableFuture.runAsync(() -> {
                    org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(attributes);
                    try {
                        emit.run();
                    } finally {
                        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
                    }
                }, task -> new Thread(task).start()).join();
                org.mockito.Mockito.verify(extractor).extractContext();
            });

            org.mockito.Mockito.clearInvocations(extractor);
            emit.run();
            org.mockito.Mockito.verify(extractor).extractContext();
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
    }

    record Counted(@dev.guard4j.MetricTag boolean bot, java.util.concurrent.atomic.AtomicInteger calls)
            implements ObservableEvent {
        @Override
        public int metric() {
            calls.incrementAndGet();
            return 3;
        }
    }

    @Test
    void shouldAskTheEventForItsMetricOnceWhenRecording() {
        var calls = new java.util.concurrent.atomic.AtomicInteger();

        new MicrometerEventMetrics(meterRegistry).record(new Counted(true, calls), Severity.INFO);

        assertThat(calls).hasValue(1);
        assertThat(meterRegistry.get("guard4j.events").counter().count()).isEqualTo(3.0);
        assertThat(meterRegistry.get("guard4j.event.counted").tag("bot", "true").counter().count()).isEqualTo(3.0);
    }

    private record TestEvent(int metric) implements ObservableEvent {}

    /** The processor as the auto-configuration builds it with a MeterRegistry. */
    private SpringObservabilityProcessor processorFor(ContextExtractor extractor) {
        return new SpringObservabilityProcessor(new MicrometerEventMetrics(meterRegistry), extractor);
    }
}
