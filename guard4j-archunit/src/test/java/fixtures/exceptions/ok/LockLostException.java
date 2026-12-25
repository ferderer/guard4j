package fixtures.exceptions.ok;

/** Caught where it is thrown; carries no Guard4j error. */
public class LockLostException extends RuntimeException {
    private final String lock;

    public LockLostException(String lock) {
        this.lock = lock;
    }

    public String lock() {
        return lock;
    }
}
