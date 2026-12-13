package lk.lendivo.payment.exception;

import java.util.Collections;
import java.util.Map;

public class PaymentValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public PaymentValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = fieldErrors == null ? Map.of() : Collections.unmodifiableMap(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
