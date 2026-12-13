package lk.lendivo.payment.domain;

public enum PaymentAttemptStatus {
    INITIATED,
    PENDING,
    SUCCEEDED,
    FAILED,
    CANCELLED,
    CHARGED_BACK
}
