package lk.lendivo.payment.web.dto;

public record PayHereCheckoutDataResponse(
        String checkoutUrl,
        boolean sandbox,
        String merchantId,
        String returnUrl,
        String cancelUrl,
        String notifyUrl,
        String orderId,
        String items,
        String currency,
        String amount,
        String firstName,
        String lastName,
        String email,
        String phone,
        String address,
        String city,
        String country,
        String hash,
        String custom1,
        String custom2
) {
}
