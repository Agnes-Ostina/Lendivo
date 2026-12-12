package lk.lendivo.inspection.exception;

import java.util.Map;

public class InspectionValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public InspectionValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
