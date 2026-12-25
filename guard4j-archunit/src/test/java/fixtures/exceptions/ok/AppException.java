package fixtures.exceptions.ok;

import dev.guard4j.Guard4jError;
import dev.guard4j.error.Guard4jException;

/** The application's own exception: a subclass may even keep the error in a field. */
public class AppException extends Guard4jException {
    private final Guard4jError origin;

    public AppException(Guard4jError error) {
        super(error);
        this.origin = error;
    }

    public Guard4jError origin() {
        return origin;
    }
}
