package lk.lendivo.pricing.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.pricing.domain.AdvancePaymentType;
import lk.lendivo.pricing.domain.LateFeeUnit;

public record SavePricingRuleRequest(
        UUID shopId,

        @NotBlank(message = "Rule name is required.")
        @Size(max = 120, message = "Rule name must not exceed 120 characters.")
        String ruleName,

        @NotNull(message = "Rental rate is required.")
        @DecimalMin(value = "0.01", message = "Rental rate must be greater than zero.")
        @Digits(integer = 10, fraction = 2, message = "Rental rate must have at most 2 decimal places.")
        BigDecimal rentalRate,

        @NotNull(message = "Rental rate unit is required.")
        RentalRateUnit rentalRateUnit,

        @NotNull(message = "Minimum rental duration is required.")
        @Min(value = 1, message = "Minimum rental duration must be at least 1.")
        Integer minRentalDuration,

        @NotNull(message = "Advance payment type is required.")
        AdvancePaymentType advancePaymentType,

        @NotNull(message = "Advance payment value is required.")
        @DecimalMin(value = "0.00", message = "Advance payment value cannot be negative.")
        @Digits(integer = 10, fraction = 2, message = "Advance payment value must have at most 2 decimal places.")
        BigDecimal advancePaymentValue,

        @NotNull(message = "Refundable deposit is required.")
        @DecimalMin(value = "0.00", message = "Refundable deposit cannot be negative.")
        @Digits(integer = 10, fraction = 2, message = "Refundable deposit must have at most 2 decimal places.")
        BigDecimal refundableDeposit,

        @NotNull(message = "Late fee amount is required.")
        @DecimalMin(value = "0.00", message = "Late fee amount cannot be negative.")
        @Digits(integer = 10, fraction = 2, message = "Late fee amount must have at most 2 decimal places.")
        BigDecimal lateFeeAmount,

        @NotNull(message = "Late fee unit is required.")
        LateFeeUnit lateFeeUnit,

        @Size(max = 255, message = "Additional charge description must not exceed 255 characters.")
        String additionalChargeDescription,

        @NotNull(message = "Additional charge amount is required.")
        @DecimalMin(value = "0.00", message = "Additional charge amount cannot be negative.")
        @Digits(integer = 10, fraction = 2, message = "Additional charge amount must have at most 2 decimal places.")
        BigDecimal additionalChargeAmount,

        LocalDate effectiveFrom,

        LocalDate effectiveTo
) {
}
