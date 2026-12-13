package lk.lendivo.relocation.exception;

import java.util.Collections;
import java.util.Map;

public class RelocationValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public RelocationValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = fieldErrors == null ? Map.of() : Collections.unmodifiableMap(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
