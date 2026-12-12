package lk.lendivo.pricing.exception;

import java.util.Map;

public class PricingValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public PricingValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
