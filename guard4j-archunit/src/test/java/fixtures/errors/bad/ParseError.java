package fixtures.errors.bad;

import dev.guard4j.Guard4jError;

public record ParseError(String name, String message) implements Guard4jError {}
