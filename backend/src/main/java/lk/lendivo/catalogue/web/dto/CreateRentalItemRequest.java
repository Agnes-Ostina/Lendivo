package lk.lendivo.catalogue.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.domain.RentalRateUnit;

public record CreateRentalItemRequest(
        @NotNull(message = "Owner type is required.")
        RentalItemOwnerType ownerType,

        UUID shopId,

        UUID shopLocationId,

        @NotNull(message = "Category is required.")
        Long categoryId,

        @NotBlank(message = "Item name is required.")
        @Size(max = 150, message = "Item name must not exceed 150 characters.")
        String name,

        @NotBlank(message = "Description is required.")
        @Size(max = 3000, message = "Description must not exceed 3000 characters.")
        String description,

        @NotNull(message = "Rental rate is required.")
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

        @Valid
        ItemConditionRequest condition,

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        UUID providerProfileId
) {
}
