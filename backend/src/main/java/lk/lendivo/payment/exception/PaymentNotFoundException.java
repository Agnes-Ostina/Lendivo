package lk.lendivo.payment.exception;

public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException() {
        super("Payment transaction was not found.");
    }

    public PaymentNotFoundException(String message) {
        super(message);
    }
}
