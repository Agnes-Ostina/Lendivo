package lk.lendivo.inspection.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateInspectionRequest(
        @NotNull(message = "Rental item ID is required.")
        UUID rentalItemId,

        @Size(max = 1000, message = "Observed condition must not exceed 1000 characters.")
        String observedCondition,

        @Size(max = 2000, message = "Condition notes must not exceed 2000 characters.")
        String conditionNotes,

        @Size(max = 1000, message = "Missing accessories must not exceed 1000 characters.")
        String missingAccessories,

        @Size(max = 1000, message = "Remarks must not exceed 1000 characters.")
        String remarks
) {
}
