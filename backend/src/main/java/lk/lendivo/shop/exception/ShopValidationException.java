package lk.lendivo.shop.exception;

import java.util.Map;

public class ShopValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public ShopValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
