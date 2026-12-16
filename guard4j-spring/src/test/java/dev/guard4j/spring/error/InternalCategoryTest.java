package dev.guard4j.spring.error;

import dev.guard4j.CoreError;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import dev.guard4j.error.Category;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ADR-002: failures that a retry cannot fix are INTERNAL (not retryable); transient
 * infrastructure failures stay SYSTEM (retryable).
 */
class InternalCategoryTest {

    @Test
    void onlyTransientPersistenceFailuresInviteARetry() {
        var resolver = new SpringErrorResolver();
        var serializer = new DefaultErrorSerializer();
        for (var failure : new RuntimeException[] {
                new jakarta.persistence.TransactionRequiredException(),
                new org.springframework.dao.DataAccessResourceFailureException("unavailable"),
                new org.springframework.transaction.CannotCreateTransactionException("failed")}) {
            var response = serializer.serialize(resolver.resolve(failure), java.util.Map.of());
            assertThat(response.status()).isEqualTo(500);
            assertThat(response.error()).as(failure.getClass().getName()).containsEntry("retryable", false);
        }
        for (var failure : new RuntimeException[] {
                new jakarta.persistence.OptimisticLockException(),
                new org.springframework.dao.OptimisticLockingFailureException("stale")}) {
            var response = serializer.serialize(resolver.resolve(failure), java.util.Map.of());
            assertThat(response.status()).isEqualTo(409);
            assertThat(response.error()).as(failure.getClass().getName()).containsEntry("retryable", false);
        }
        for (var failure : new RuntimeException[] {
                new jakarta.persistence.QueryTimeoutException(), new jakarta.persistence.LockTimeoutException(),
                new jakarta.persistence.PessimisticLockException(), new org.springframework.dao.CannotAcquireLockException("busy")}) {
            var response = serializer.serialize(resolver.resolve(failure), java.util.Map.of());
            assertThat(response.status()).isEqualTo(503);
            assertThat(response.error()).as(failure.getClass().getName()).containsEntry("retryable", true);
        }
    }

    @Test
    void internalFailuresAreNotRetryable() {
        assertThat(SpringError.NOT_IMPLEMENTED.category()).isEqualTo(Category.INTERNAL);
        assertThat(SpringError.NOT_IMPLEMENTED.isRetryable()).isFalse();
    }

    @Test
    void transientFailuresStayRetryable() {
        assertThat(SpringError.SERVICE_UNAVAILABLE.isRetryable()).isTrue();
        assertThat(CoreError.DATABASE_UNAVAILABLE.isRetryable()).isTrue();
    }

    @Test
    void unknownServerStatusIsInternal() {
        assertThat(new HttpStatusError(507).category()).isEqualTo(Category.INTERNAL);
        assertThat(new HttpStatusError(507).isRetryable()).isFalse();
    }

    @Test
    void internalErrorsAreLoggedWithTheirCause() {
        var logger = (Logger) LoggerFactory.getLogger(LevelCategoryErrorLogger.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            new LevelCategoryErrorLogger().log(CoreError.INTERNAL_ERROR, new IllegalStateException("bug"),
                new MockHttpServletRequest("GET", "/x"));
        } finally {
            logger.detachAppender(appender);
        }
        assertThat(appender.list).singleElement().satisfies(e -> assertThat(e.getThrowableProxy()).isNotNull());
    }
}
