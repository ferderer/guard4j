package dev.guard4j.error;

/**
 * Classification dimension for retry logic and error grouping.
 *
 * <p>Orthogonal to {@link dev.guard4j.Guard4jError} — implement alongside it on error enums
 * that need category-based behavior like automatic retry decisions.
 */
public interface Categorizable {

    /**
     * Category for error classification and retry logic.
     *
     * @return the error category
     */
    Category category();

    /**
     * Whether this error should be retryable by clients.
     * Delegates to {@link Category#isRetryable()}.
     *
     * @return true if retryable
     */
    default boolean isRetryable() {
        return category().isRetryable();
    }
}
