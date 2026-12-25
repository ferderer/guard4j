package dev.guard4j.spring.internal.error;

import dev.guard4j.spring.error.SpringError;
import dev.guard4j.CoreError;
import org.junit.jupiter.api.Test;
import org.springframework.security.acls.model.NotFoundException;
import org.springframework.security.authentication.AccountExpiredException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.security.web.csrf.InvalidCsrfTokenException;
import org.springframework.security.web.csrf.MissingCsrfTokenException;
import org.springframework.security.web.firewall.RequestRejectedException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spring Security mapping of {@link SpringError} (ADR-011).
 */
class SpringErrorSecurityMappingTest {
    private final SpringErrorResolver resolver = new SpringErrorResolver();

    @Test
    void accountStatesAreNotToldApartFromWrongCredentials() {
        for (var ex : new AuthenticationException[] {new UsernameNotFoundException("x"), new BadCredentialsException("x"),
                new LockedException("x"), new DisabledException("x"), new AccountExpiredException("x")}) {
            assertThat(resolver.resolve(ex)).as(ex.getClass().getSimpleName())
                .isEqualTo(CoreError.INVALID_CREDENTIALS);
        }
    }

    @Test
    void groupsRelatedExceptions() {
        assertThat(resolver.resolve(new BadJwtException("x"))).isEqualTo(CoreError.INVALID_CREDENTIALS);
        assertThat(resolver.resolve(new InvalidCsrfTokenException(new DefaultCsrfToken("X-CSRF", "_csrf", "a"), "b"))).isEqualTo(SpringError.CSRF_ERROR);
        assertThat(resolver.resolve(new MissingCsrfTokenException("x"))).isEqualTo(SpringError.CSRF_ERROR);
        assertThat(resolver.resolve(new RequestRejectedException("x"))).isEqualTo(SpringError.BAD_REQUEST);
        assertThat(resolver.resolve(new NotFoundException("x"))).isEqualTo(CoreError.RESOURCE_NOT_FOUND);
        assertThat(resolver.resolve(new AuthenticationServiceException("x")))
            .isEqualTo(CoreError.INTERNAL_ERROR);
    }

    @Test
    void unlistedSpringSecurityExceptionIsAnInternalError() {
        var unlisted = new org.springframework.security.guard4jtest.UnlistedSecurityException();
        assertThat(resolver.resolve(unlisted)).isEqualTo(CoreError.INTERNAL_ERROR);
    }

    /** Fix 12: the switch is asked for every class of the hierarchy, the most specific match wins. */
    @Test
    void subclassesMapLikeTheirNearestMappedSuperclass() {
        assertThat(resolver.resolve(new BadCredentialsException("x") {}))
            .isEqualTo(CoreError.INVALID_CREDENTIALS);
        assertThat(resolver.resolve(new org.springframework.dao.DataIntegrityViolationException("x") {}))
            .isEqualTo(CoreError.RESOURCE_CONFLICT);
        assertThat(resolver.resolve(new org.springframework.dao.DuplicateKeyException("x")))
            .isEqualTo(CoreError.RESOURCE_ALREADY_EXISTS);
        assertThat(resolver.resolve(new org.springframework.dao.QueryTimeoutException("x")))
            .as("abstract TransientDataAccessException")
            .isEqualTo(CoreError.DATABASE_UNAVAILABLE);
        assertThat(resolver.resolve(new java.io.FileNotFoundException("x")))
            .isEqualTo(CoreError.INTERNAL_ERROR);
    }

    /**
     * Review finding 2: generic JDK exceptions are often internal failures (Spring's Assert throws
     * IllegalArgumentException/IllegalStateException), so they must not become 4xx or 501.
     * Client errors are thrown as Guard4jException with the application's own error.
     */
    @Test
    void genericJdkExceptionsAreServerErrors() {
        for (var ex : new Exception[] {new IllegalArgumentException("x"), new NumberFormatException("x"),
                new IllegalStateException("x"), new java.util.concurrent.CancellationException("x"),
                new UnsupportedOperationException("x"), new SecurityException("x")}) {
            assertThat(resolver.resolve(ex)).isEqualTo(CoreError.INTERNAL_ERROR);
        }
    }

    @Test
    void unmappedSubclassesOfSpringSecurityAreInternalErrors() {
        assertThat(resolver.resolve(new AuthenticationException("x") {}))
            .isEqualTo(CoreError.INTERNAL_ERROR);
    }
}
