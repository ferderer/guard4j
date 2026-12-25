package dev.guard4j.error;

/**
 * One violated constraint. The rejected value is not sent back: it can be a password or another
 * secret, and response bodies end up in proxy logs and error trackers. The client knows what it
 * sent.
 *
 * @param code the simple name of the constraint, e.g. {@code Size}
 * @param path the field or parameter; empty for class-level constraints
 */
public record FieldError(String code, String path) {}
