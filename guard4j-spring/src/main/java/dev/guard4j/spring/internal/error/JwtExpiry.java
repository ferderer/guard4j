package dev.guard4j.spring.internal.error;

import org.springframework.security.oauth2.jwt.JwtValidationException;

/**
 * Whether a JWT failed validation for no other reason than its expiry (ADR-011). Spring Security has one
 * error code for every failure, {@code invalid_token}; only the description its
 * {@code JwtTimestampValidator} writes names the expiry. Any other text counts as not expired, so an
 * unknown validator leads to a new login, never to a useless refresh.
 *
 * <p>The only class that references {@code spring-security-oauth2-jose}, which is optional. It is
 * loaded only after a {@code JwtValidationException} was thrown.
 */
final class JwtExpiry {

    private JwtExpiry() {
    }

    static boolean isOnlyExpired(Throwable ex) {
        var errors = ((JwtValidationException) ex).getErrors();
        return !errors.isEmpty() && errors.stream().allMatch(error ->
            error.getDescription() != null && error.getDescription().startsWith("Jwt expired at "));
    }
}
