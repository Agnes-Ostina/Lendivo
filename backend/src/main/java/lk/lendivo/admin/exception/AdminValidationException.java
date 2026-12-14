package lk.lendivo.admin.exception;

import java.util.Collections;
import java.util.Map;

public class AdminValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public AdminValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = fieldErrors == null ? Map.of() : Collections.unmodifiableMap(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
