package fixtures.errors.ok;

import dev.guard4j.error.HttpStatus;
import dev.guard4j.error.WebError;

/** An enum with a constant body, which compiles to an anonymous class of its own. */
public enum OrderError implements WebError, Audited {
    ORDER_NOT_FOUND,
    ORDER_LOCKED {
        @Override
        public HttpStatus httpStatus() {
            return HttpStatus.CONFLICT;
        }
    };

    @Override
    public HttpStatus httpStatus() {
        return HttpStatus.NOT_FOUND;
    }

    @Override
    public String message() {
        return "Order error";
    }
}
