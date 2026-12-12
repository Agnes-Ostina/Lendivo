package lk.lendivo.pricing.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record RecordDamageDeductionRequest(
        UUID rentalItemId,

        UUID inspectionId,

        @NotNull(message = "Deduction amount is required.")
        @DecimalMin(value = "0.01", message = "Deduction amount must be greater than zero.")
        @Digits(integer = 10, fraction = 2, message = "Deduction amount must have at most 2 decimal places.")
        BigDecimal amount,

        @NotBlank(message = "A clear damage reason is required.")
        @Size(max = 500, message = "Reason must not exceed 500 characters.")
        String reason
) {
}
