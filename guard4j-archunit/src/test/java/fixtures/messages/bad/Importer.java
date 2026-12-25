package fixtures.messages.bad;

import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;

import java.util.Optional;

public class Importer {

    public void parse(String text) {
        try {
            parseOrFail(text);
        } catch (ParseException e) {
            throw new Guard4jException(CoreError.VALIDATION_FAILED).expose("ursache", e.getOriginalMessage());
        }
    }

    public String find(Optional<String> value, String text) {
        try {
            parseOrFail(text);
            return value.orElseThrow();
        } catch (ParseException e) {
            return value.orElseThrow(() -> new Guard4jException(CoreError.VALIDATION_FAILED).expose("x", e.getMessage()));
        }
    }

    private static void parseOrFail(String text) throws ParseException {
        throw new ParseException(text);
    }
}
