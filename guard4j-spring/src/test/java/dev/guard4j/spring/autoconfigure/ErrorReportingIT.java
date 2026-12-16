package dev.guard4j.spring.autoconfigure;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CopyOnWriteArrayList;

import static dev.guard4j.spring.autoconfigure.WebHandlerTestApp.send;
import static org.assertj.core.api.Assertions.assertThat;

/** One log line with the request context and one count per error, over a real server. */
@SpringBootTest(classes = WebHandlerTestApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "guard4j.observability.metrics-prefix=it")
class ErrorReportingIT {

    @Value("${local.server.port}")
    int port;

    @Autowired
    MeterRegistry registry;

    @Test
    void oneLineAndOneCounter() throws Exception {
        send(port, "GET", "/guard4j");   // the first request initializes the dispatcher servlet
        var before = errorsCounted();
        var lines = new CopyOnWriteArrayList<ILoggingEvent>();
        var appender = new AppenderBase<ILoggingEvent>() {
            @Override
            protected void append(ILoggingEvent event) {
                event.prepareForDeferredProcessing();   // keeps the MDC of the request thread
                lines.add(event);
            }
        };
        var root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        appender.setContext(root.getLoggerContext());
        appender.start();
        root.addAppender(appender);

        try (var client = HttpClient.newHttpClient()) {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/guard4j"))
                .DELETE()
                .header("X-Correlation-ID", "c-42")
                .header("X-User-ID", "admin")
                .build();
            assertThat(client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(405);
        } finally {
            root.detachAppender(appender);
        }

        assertThat(lines).singleElement().satisfies(line -> {
            assertThat(line.getFormattedMessage()).isEqualTo(
                "405 METHOD_NOT_ALLOWED — DELETE /guard4j (HttpRequestMethodNotSupportedException)");
            assertThat(line.getMDCPropertyMap()).containsEntry("correlationId", "c-42").doesNotContainKey("userId");
        });
        assertThat(errorsCounted()).isEqualTo(before + 1);
        assertThat(registry.getMeters()).extracting(Meter::getId).extracting(Meter.Id::getName)
            .doesNotContain("it.events");
    }

    private double errorsCounted() {
        return registry.find("it.http.errors").counters().stream().mapToDouble(c -> c.count()).sum();
    }
}
