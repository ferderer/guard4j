package dev.guard4j.spring.internal.observability;

import dev.guard4j.spring.api.UserIdSource;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * {@link UserIdSource} that reads the authenticated principal's name from Spring Security.
 *
 * <p>It is created only when Spring Security is on the classpath (ADR-010).
 */
public class SecurityContextUserIdSource implements UserIdSource {

    @Override
    public Optional<String> currentUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            return Optional.of(auth.getName());
        }
        return Optional.empty();
    }
}
