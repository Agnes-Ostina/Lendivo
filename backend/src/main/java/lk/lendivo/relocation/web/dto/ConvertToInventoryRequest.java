package lk.lendivo.relocation.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;

/**
 * Captures the catalogue-required rental pricing and inventory details needed to convert
 * a SHOP_ACCEPTED relocation submission into a DRAFT shop rental catalogue item.
 */
public record ConvertToInventoryRequest(
        UUID shopLocationId,

        @Size(max = 150, message = "Item name must not exceed 150 characters.")
        String itemName,

        @Size(max = 3000, message = "Description must not exceed 3000 characters.")
        String itemDescription,

        @NotNull(message = "Rental rate is required to create catalogue inventory.")
        @DecimalMin(value = "0.01", message = "Rental rate must be greater than zero.")
        @Digits(integer = 10, fraction = 2, message = "Rental rate must have at most 2 decimal places.")
        BigDecimal rentalRate,

        @NotNull(message = "Rental rate unit is required.")
        RentalRateUnit rentalRateUnit,

        @NotNull(message = "Refundable deposit is required.")
        @DecimalMin(value = "0.00", message = "Refundable deposit cannot be negative.")
        @Digits(integer = 10, fraction = 2, message = "Refundable deposit must have at most 2 decimal places.")
        BigDecimal refundableDeposit,

        @NotNull(message = "Total quantity is required.")
        @Min(value = 1, message = "Total quantity must be at least 1.")
        Integer totalQuantity,

        @Size(max = 1000, message = "Conversion note must not exceed 1000 characters.")
        String conversionNote
) {
}
