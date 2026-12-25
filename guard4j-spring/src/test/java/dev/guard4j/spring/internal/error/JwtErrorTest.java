package dev.guard4j.spring.internal.error;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import dev.guard4j.CoreError;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

import java.time.Instant;
import java.util.Date;
import javax.crypto.spec.SecretKeySpec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * An expired JWT invites a refresh, every other rejected one a new login (ADR-011). Against Spring
 * Security's real decoder and validators: a changed description there must fail here.
 */
class JwtErrorTest {

    private static final byte[] KEY = "0123456789abcdef0123456789abcdef".getBytes();
    private static final byte[] OTHER_KEY = "fedcba9876543210fedcba9876543210".getBytes();

    private final SpringErrorResolver resolver = new SpringErrorResolver();
    private final NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(new SecretKeySpec(KEY, "HmacSHA256")).build();

    private static String token(byte[] key, Instant notBefore, Instant expiry) throws Exception {
        var claims = new JWTClaimsSet.Builder().subject("jane").issuer("https://other.example")
            .notBeforeTime(Date.from(notBefore)).expirationTime(Date.from(expiry)).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(key));
        return jwt.serialize();
    }

    private static final Instant NOW = Instant.now();
    private static final Instant PAST = NOW.minusSeconds(3600);
    private static final Instant FUTURE = NOW.plusSeconds(3600);

    private JwtException rejected(String token) {
        return catchThrowableOfType(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void anExpiredTokenIsTokenExpired() throws Exception {
        var expired = rejected(token(KEY, PAST.minusSeconds(60), PAST));

        assertThat(resolver.resolve(expired)).isEqualTo(CoreError.TOKEN_EXPIRED);
        assertThat(resolver.resolve(new InvalidBearerTokenException(expired.getMessage(), expired)))
            .as("as Spring Security's bearer token filter reports it").isEqualTo(CoreError.TOKEN_EXPIRED);
    }

    @Test
    void anyOtherRejectedTokenIsInvalidCredentials() throws Exception {
        var forged = rejected(token(OTHER_KEY, PAST, FUTURE));

        assertThat(resolver.resolve(forged)).as("wrong signature").isEqualTo(CoreError.INVALID_CREDENTIALS);
        assertThat(resolver.resolve(new InvalidBearerTokenException("x", forged))).isEqualTo(CoreError.INVALID_CREDENTIALS);
        assertThat(resolver.resolve(rejected(token(OTHER_KEY, PAST.minusSeconds(60), PAST))))
            .as("wrong signature and expired").isEqualTo(CoreError.INVALID_CREDENTIALS);
        assertThat(resolver.resolve(rejected(token(KEY, FUTURE, FUTURE.plusSeconds(60)))))
            .as("not valid yet").isEqualTo(CoreError.INVALID_CREDENTIALS);
        assertThat(resolver.resolve(rejected("garbage"))).isEqualTo(CoreError.INVALID_CREDENTIALS);
    }

    /** A refresh does not help a token of another issuer. */
    @Test
    void anExpiredTokenWithAnotherFaultIsInvalidCredentials() throws Exception {
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            new JwtTimestampValidator(), new JwtIssuerValidator("https://issuer.example")));

        assertThat(resolver.resolve(rejected(token(KEY, PAST.minusSeconds(60), PAST))))
            .isEqualTo(CoreError.INVALID_CREDENTIALS);
    }
}
