package lk.lendivo.relocation.web.dto;

import jakarta.validation.constraints.Size;

public record ShopDecisionRequest(
        @Size(max = 1500, message = "Reason must not exceed 1500 characters.")
        String reason
) {
}
