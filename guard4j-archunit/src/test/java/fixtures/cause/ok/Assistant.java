package fixtures.cause.ok;

import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;

public class Assistant {

    public String answer(String prompt) {
        try {
            return ask(prompt);
        } catch (IllegalStateException e) {
            throw new Guard4jException(CoreError.EXTERNAL_SERVICE_ERROR).log("reason", "model refused");
        }
    }

    private static String ask(String prompt) {
        throw new IllegalStateException(prompt);
    }
}
