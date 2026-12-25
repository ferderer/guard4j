package fixtures.cause.bad;

import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;

public class Assistant {

    public String answer(String prompt) {
        try {
            return ask(prompt);
        } catch (IllegalStateException e) {
            throw new Guard4jException(CoreError.EXTERNAL_SERVICE_ERROR, e);
        }
    }

    public String summarize(String prompt) {
        try {
            return ask(prompt);
        } catch (IllegalStateException e) {
            throw new Guard4jException(CoreError.EXTERNAL_SERVICE_ERROR).log("reason", e.getMessage());
        }
    }

    public String translate(String prompt) {
        try {
            return ask(prompt);
        } catch (IllegalStateException e) {
            var error = new Guard4jException(CoreError.EXTERNAL_SERVICE_ERROR);
            error.initCause(e);
            throw error;
        }
    }

    private static String ask(String prompt) {
        throw new IllegalStateException(prompt);
    }
}
