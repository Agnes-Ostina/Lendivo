package lk.lendivo.payment.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record ConfirmPhysicalPaymentRequest(
        @NotNull(message = "Transaction ID is required.")
        UUID transactionId,

        @NotNull(message = "Confirmed amount is required.")
        @DecimalMin(value = "0.01", message = "Confirmed amount must be greater than zero.")
        BigDecimal confirmedAmount,

        @Size(min = 3, max = 10, message = "Currency code must be between 3 and 10 characters.")
        String currency,

        @Size(max = 100, message = "Receipt reference must not exceed 100 characters.")
        String receiptReference,

        @Size(max = 500, message = "Notes must not exceed 500 characters.")
        String notes
) {
}
