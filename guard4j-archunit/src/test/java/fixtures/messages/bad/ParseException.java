package fixtures.messages.bad;

/** Like Jackson's JsonProcessingException. */
public class ParseException extends Exception {
    public ParseException(String message) {
        super(message);
    }

    public String getOriginalMessage() {
        return getMessage();
    }
}
