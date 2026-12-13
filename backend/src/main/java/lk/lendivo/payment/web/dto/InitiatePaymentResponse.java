package lk.lendivo.payment.web.dto;

public record InitiatePaymentResponse(
        PaymentTransactionResponse transaction,
        PayHereCheckoutDataResponse payHereCheckout
) {
}
