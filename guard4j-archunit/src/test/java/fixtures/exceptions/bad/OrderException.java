package fixtures.exceptions.bad;

import dev.guard4j.CoreError;

public class OrderException extends RuntimeException {
    private final CoreError error;

    public OrderException(CoreError error) {
        this.error = error;
    }

    public CoreError error() {
        return error;
    }
}
