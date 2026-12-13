package lk.lendivo.payment.exception;

import org.springframework.http.HttpStatus;

public class PaymentCallbackRejectedException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    public PaymentCallbackRejectedException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
