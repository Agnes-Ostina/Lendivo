package lk.lendivo.relocation.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;
import lk.lendivo.relocation.domain.PreferredContactMethod;
import lk.lendivo.relocation.domain.RelocationItemCondition;

public record CreateRelocationSubmissionRequest(
        @NotNull(message = "Participating shop is required.")
        UUID assignedShopId,

        @NotNull(message = "Category is required.")
        Long categoryId,

        @NotBlank(message = "Item title is required.")
        @Size(max = 150, message = "Item title must not exceed 150 characters.")
        String itemTitle,

        @NotBlank(message = "Item description is required.")
        @Size(max = 3000, message = "Item description must not exceed 3000 characters.")
        String itemDescription,

        @Size(max = 120, message = "Brand or model must not exceed 120 characters.")
        String brandOrModel,

        @NotNull(message = "Item condition is required.")
        RelocationItemCondition itemCondition,

        @Size(max = 1500, message = "Existing defects must not exceed 1500 characters.")
        String existingDefects,

        @Size(max = 1500, message = "Condition notes must not exceed 1500 characters.")
        String conditionNotes,

        @DecimalMin(value = "0.01", message = "Expected selling price must be greater than zero.")
        @Digits(integer = 10, fraction = 2, message = "Expected selling price must have at most 2 decimal places.")
        BigDecimal expectedSellingPrice,

        @NotBlank(message = "Contact name is required.")
        @Size(max = 150, message = "Contact name must not exceed 150 characters.")
        String contactName,

        @NotBlank(message = "Contact phone number is required.")
        @Size(max = 30, message = "Contact phone number must not exceed 30 characters.")
        String contactPhone,

        PreferredContactMethod preferredContactMethod,

        @NotBlank(message = "Collection address is required.")
        @Size(max = 500, message = "Collection address must not exceed 500 characters.")
        String collectionAddress,

        @NotBlank(message = "Collection city is required.")
        @Size(max = 100, message = "Collection city must not exceed 100 characters.")
        String collectionCity,

        @Size(max = 1000, message = "Collection instructions must not exceed 1000 characters.")
        String collectionInstructions,

        @Size(max = 1500, message = "Additional notes must not exceed 1500 characters.")
        String additionalNotes,

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        UUID sellerUserId
) {
}
