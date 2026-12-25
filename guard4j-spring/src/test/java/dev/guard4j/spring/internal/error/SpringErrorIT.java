package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.error.SpringError;
import dev.guard4j.error.WebError;
import dev.guard4j.CoreError;
import org.junit.jupiter.api.Test;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for SpringError exception mapping.
 */
class SpringErrorIT {
    private final SpringErrorResolver resolver = new SpringErrorResolver();

    @Test
    void shouldMapKnownExceptionDirectly() {
        AccessDeniedException exception = new AccessDeniedException("Access denied");

        WebError error = resolver.resolve(exception);

        assertThat(error).isEqualTo(CoreError.ACCESS_DENIED);
        assertThat(error.message()).isEqualTo("Access denied");
        assertThat(error.httpStatus().value()).isEqualTo(403);
    }

    @Test
    void shouldMapValidationExceptionDirectly() {
        MissingServletRequestParameterException exception =
            new MissingServletRequestParameterException("param", "String");

        WebError error = resolver.resolve(exception);

        assertThat(error).isEqualTo(SpringError.MISSING_PARAMETER);
        assertThat(error.message()).isEqualTo("Required request parameter is missing");
        assertThat(error.httpStatus().value()).isEqualTo(400);
    }

    @Test
    void unmappedExceptionsAreInternalErrors() {
        assertThat(resolver.resolve(new RuntimeException("x"))).isEqualTo(CoreError.INTERNAL_ERROR);
        assertThat(resolver.resolve(null)).isEqualTo(CoreError.INTERNAL_ERROR);
        assertThat(resolver.resolve(new RuntimeException("x"))).isEqualTo(CoreError.INTERNAL_ERROR);
    }

    /** A missing route is Guard4j's ENDPOINT_NOT_FOUND; a 404 the application answers means missing data. */
    @Test
    void missingRouteAndMissingDataAreDifferentErrors() {
        var noRoute = new NoResourceFoundException(HttpMethod.GET, "/api", "nowhere");
        var noData = new ResponseStatusException(HttpStatus.NOT_FOUND);

        assertThat(resolver.resolve(noRoute)).isEqualTo(SpringError.ENDPOINT_NOT_FOUND);
        assertThat(resolver.resolve(noData)).isEqualTo(CoreError.RESOURCE_NOT_FOUND);
        assertThat(resolver.resolve(new EmptyResultDataAccessException(1)))
            .isEqualTo(CoreError.RESOURCE_NOT_FOUND);
    }

    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NOT_FOUND)
    static class FileGone extends java.io.IOException {}

    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CONFLICT)
    static class StaleEntity extends jakarta.persistence.PersistenceException {}

    /** ADR-007: the status is kept, also below a general exception. */
    @Test
    void subclassesOfGeneralExceptionsKeepTheirStatus() {
        assertThat(resolver.resolve(new FileGone())).isEqualTo(CoreError.RESOURCE_NOT_FOUND);
        assertThat(resolver.resolve(new StaleEntity()).httpStatus().value()).isEqualTo(409);
        assertThat(resolver.resolve(new java.io.IOException("x"))).isEqualTo(CoreError.INTERNAL_ERROR);
    }
}
