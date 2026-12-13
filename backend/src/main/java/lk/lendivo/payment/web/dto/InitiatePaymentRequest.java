package lk.lendivo.payment.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;
import lk.lendivo.payment.domain.PaymentMethod;
import lk.lendivo.payment.domain.PaymentPurpose;

/**
 * Initiates a payment transaction for an authenticated customer's reservation.
 * Authoritative amounts are always resolved on the server from persisted Issue #12 records;
 * if the optional expectedAmount is provided and does not match, the request is rejected.
 */
public record InitiatePaymentRequest(
        @NotNull(message = "Reservation ID is required.")
        UUID reservationId,

        @NotNull(message = "Payment purpose is required.")
        PaymentPurpose paymentPurpose,

        @NotNull(message = "Payment method is required.")
        PaymentMethod paymentMethod,

        @Size(min = 3, max = 10, message = "Currency code must be between 3 and 10 characters.")
        String currency,

        @DecimalMin(value = "0.01", message = "Expected amount must be greater than zero.")
        BigDecimal expectedAmount
) {
}
