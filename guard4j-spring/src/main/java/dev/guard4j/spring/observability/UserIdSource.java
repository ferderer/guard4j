package dev.guard4j.spring.observability;

import java.util.Optional;

/**
 * Supplies the ID of the current user for the log context. Register your own bean to use another
 * source, for example a JWT claim.
 *
 * <p>By default the user ID is never read from a request header: the client could claim to be
 * anyone (ADR-015).
 */
@FunctionalInterface
public interface UserIdSource {

    /** A source that knows no user. */
    UserIdSource NONE = Optional::empty;

    Optional<String> currentUserId();
}
