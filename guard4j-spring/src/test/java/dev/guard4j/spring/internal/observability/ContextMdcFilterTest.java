package dev.guard4j.spring.internal.observability;

import dev.guard4j.spring.autoconfigure.Guard4jProperties;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ContextMdcFilterTest {

    private final AtomicReference<String> user = new AtomicReference<>();
    private final SpringContextExtractor extractor = new SpringContextExtractor(
        new Guard4jProperties.Context(true, List.of()), () -> Optional.ofNullable(user.get()));
    private final ContextMdcFilter filter = new ContextMdcFilter(extractor);
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/orders");

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private Map<String, String> mdcDuringTheRequest() throws Exception {
        return mdcDuringTheRequest(filter);
    }

    private Map<String, String> mdcDuringTheRequest(ContextMdcFilter filter) throws Exception {
        var seen = new HashMap<String, String>();
        FilterChain chain = (req, res) -> seen.putAll(copyOfMdc());
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        return seen;
    }

    private static Map<String, String> copyOfMdc() {
        var map = MDC.getCopyOfContextMap();
        return map != null ? map : Map.of();
    }

    @Test
    void headersReachTheMdcForTheDurationOfTheRequest() throws Exception {
        request.addHeader("X-Correlation-ID", "c-1");

        assertThat(mdcDuringTheRequest()).containsExactlyEntriesOf(Map.of("correlationId", "c-1"));
        assertThat(copyOfMdc()).isEmpty();
        assertThat(RequestContextHolder.getRequestAttributes()).isNull();
    }

    @Test
    void theClientCannotNameTheUser() throws Exception {
        request.addHeader("X-User-ID", "admin");
        request.addHeader("userId", "admin");
        request.addHeader("username", "admin");

        assertThat(mdcDuringTheRequest()).doesNotContainKey("userId");
    }

    @Test
    void valuesAlreadyInTheMdcStay() throws Exception {
        MDC.put("traceId", "from-tracing");
        request.addHeader("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");

        assertThat(mdcDuringTheRequest()).containsEntry("traceId", "from-tracing");
        assertThat(copyOfMdc()).containsExactlyEntriesOf(Map.of("traceId", "from-tracing"));
    }

    @Test
    void aUserAuthenticatedLaterIsThereForTheAction() throws Exception {
        var seen = new AtomicReference<String>();
        FilterChain securityChain = (req, res) -> {
            user.set("jane");
            ContextMdcFilter.runWithContext(request, () -> seen.set(MDC.get("userId")));
            assertThat(MDC.get("userId")).isNull();
        };

        filter.doFilter(request, new MockHttpServletResponse(), securityChain);

        assertThat(seen.get()).isEqualTo("jane");
    }

    @Test
    void theFilterAfterSecurityAddsOnlyTheUser() throws Exception {
        request.addHeader("X-Correlation-ID", "c-1");
        user.set("jane");

        assertThat(mdcDuringTheRequest(ContextMdcFilter.userOnly(extractor)))
            .containsExactlyEntriesOf(Map.of("userId", "jane"));
        assertThat(copyOfMdc()).isEmpty();
    }

    @Test
    void theFilterAfterSecurityTakesOnlyTheUserOfAnOwnExtractor() throws Exception {
        var own = ContextMdcFilter.userOnly(() -> Map.of("userId", "jane", "tenant", "acme"));

        assertThat(mdcDuringTheRequest(own)).containsExactlyEntriesOf(Map.of("userId", "jane"));
    }

    @Test
    void theFilterAfterSecurityExtractsNothingWhenTheUserIsKnown() throws Exception {
        MDC.put("userId", "john");
        var own = ContextMdcFilter.userOnly(() -> { throw new AssertionError("must not extract"); });

        assertThat(mdcDuringTheRequest(own)).containsExactlyEntriesOf(Map.of("userId", "john"));
    }

    @Test
    void aCustomUserIdFieldWinsAfterSecurityToo() throws Exception {
        user.set("jane");
        request.addHeader("X-Gateway-User", "gateway-jane");
        var configured = new SpringContextExtractor(new Guard4jProperties.Context(true, List.of(
            new Guard4jProperties.CustomField("userId", Guard4jProperties.FieldSource.HEADER, "X-Gateway-User"))),
            () -> Optional.ofNullable(user.get()));

        assertThat(mdcDuringTheRequest(ContextMdcFilter.userOnly(configured)))
            .containsExactlyEntriesOf(Map.of("userId", "gateway-jane"));
    }

    @Test
    void aFailingExtractorDoesNotBreakTheRequest() throws Exception {
        var passed = new AtomicReference<>(false);
        var broken = new ContextMdcFilter(() -> { throw new IllegalStateException("down"); });

        broken.doFilter(request, new MockHttpServletResponse(), (req, res) -> passed.set(true));

        assertThat(passed.get()).isTrue();
    }
}
