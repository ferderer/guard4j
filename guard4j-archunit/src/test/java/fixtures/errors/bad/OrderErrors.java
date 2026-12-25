package fixtures.errors.bad;

import dev.guard4j.Guard4jError;

public enum OrderErrors implements Guard4jError {
    ORDER_NOT_FOUND;

    @Override
    public String message() {
        return "Order not found";
    }
}
