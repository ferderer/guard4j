package fixtures.messages.ok;

import dev.guard4j.CoreError;
import dev.guard4j.error.Guard4jException;

import java.io.IOException;
import java.util.Optional;

public class Importer {

    public void read(String file) {
        try {
            load(file);
        } catch (IOException e) {
            throw new Guard4jException(CoreError.VALIDATION_FAILED, e).expose("datei", file);
        }
    }

    public void upstream(String id) {
        try {
            load(id);
        } catch (IOException e) {
            throw new Guard4jException(CoreError.EXTERNAL_SERVICE_ERROR).log("reason", e.getMessage());
        }
    }

    public String find(Optional<String> value) {
        return value.orElseThrow(() -> new Guard4jException(CoreError.RESOURCE_NOT_FOUND).expose("reason", "missing"));
    }

    private static void load(String file) throws IOException {
        throw new IOException(file);
    }
}
