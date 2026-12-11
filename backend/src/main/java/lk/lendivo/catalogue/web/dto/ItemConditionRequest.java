package lk.lendivo.catalogue.web.dto;

import jakarta.validation.constraints.Size;

public record ItemConditionRequest(
        @Size(max = 1000, message = "Pre-existing damage notes must not exceed 1000 characters.")
        String preExistingDamage,

        @Size(max = 1000, message = "Wear and tear notes must not exceed 1000 characters.")
        String wearAndTear,

        @Size(max = 1000, message = "Missing accessories notes must not exceed 1000 characters.")
        String missingAccessories,

        @Size(max = 1000, message = "Special condition notes must not exceed 1000 characters.")
        String specialNotes
) {
}
