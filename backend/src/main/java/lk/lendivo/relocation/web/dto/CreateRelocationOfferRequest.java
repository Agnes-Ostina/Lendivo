package lk.lendivo.relocation.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public record CreateRelocationOfferRequest(
        @NotNull(message = "Offer amount is required.")
        @DecimalMin(value = "0.01", message = "Offer amount must be greater than zero.")
        @Digits(integer = 10, fraction = 2, message = "Offer amount must have at most 2 decimal places.")
        BigDecimal offerAmount,

        @Size(max = 1500, message = "Offer notes must not exceed 1500 characters.")
        String offerNotes,

        Instant expiresAt
) {
}
