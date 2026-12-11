package lk.lendivo.marketplace.exception;

import java.util.Map;

public class MarketplaceValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public MarketplaceValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
