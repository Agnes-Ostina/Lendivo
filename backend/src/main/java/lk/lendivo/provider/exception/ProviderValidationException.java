package lk.lendivo.provider.exception;

import java.util.Map;

public class ProviderValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public ProviderValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
