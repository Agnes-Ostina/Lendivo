package lk.lendivo.reservation.exception;

import java.util.Map;

public class ReservationValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public ReservationValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
