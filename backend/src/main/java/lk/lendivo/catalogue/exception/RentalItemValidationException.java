package lk.lendivo.catalogue.exception;

import java.util.Map;

public class RentalItemValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public RentalItemValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
