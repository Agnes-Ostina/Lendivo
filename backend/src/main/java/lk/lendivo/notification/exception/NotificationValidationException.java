package lk.lendivo.notification.exception;

import java.util.Map;

public class NotificationValidationException extends RuntimeException {
    private final Map<String, String> fieldErrors;

    public NotificationValidationException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = fieldErrors;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
