package dev.guard4j.spring.error;

import dev.guard4j.error.HttpStatus;
import dev.guard4j.error.WebError;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

/**
 * JSON form of the {@code error} field (ADR-008: the enum with all its dimensions).
 */
class ErrorDimensionsTest {

    @Test
    void containsEveryDimensionOfASpringError() {
        assertThat(ErrorDimensions.of(SpringError.ENDPOINT_NOT_FOUND)).containsExactly(
            entry("name", "ENDPOINT_NOT_FOUND"),
            entry("code", "endpoint-not-found"),
            entry("message", "Endpoint not found"),
            entry("category", dev.guard4j.error.Category.VALIDATION),
            entry("httpStatus", 404),
            entry("retryable", false),
            entry("severity", dev.guard4j.error.Severity.INFO));
    }

    /** An application dimension needs no extra code; it does not even have to be public. */
    interface Traceable {
        boolean isTraced();
        String team();
    }

    enum ShopError implements WebError, Traceable {
        OUT_OF_STOCK {
            @Override public String team() { return "inventory"; }
        };

        @Override public HttpStatus httpStatus() { return HttpStatus.CONFLICT; }
        @Override public String message() { return "Out of stock"; }
        @Override public boolean isTraced() { return true; }
    }

    @Test
    void includesApplicationDimensionsAndConstantBodies() {
        assertThat(ErrorDimensions.of(ShopError.OUT_OF_STOCK)).containsExactly(
            entry("name", "OUT_OF_STOCK"),
            entry("code", "out-of-stock"),
            entry("message", "Out of stock"),
            entry("httpStatus", 409),
            entry("team", "inventory"),
            entry("traced", true));
    }
}
