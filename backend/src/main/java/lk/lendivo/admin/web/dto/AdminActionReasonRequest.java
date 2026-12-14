package lk.lendivo.admin.web.dto;

import jakarta.validation.constraints.Size;

public record AdminActionReasonRequest(
        @Size(max = 1000, message = "Reason must not exceed 1000 characters.")
        String reason
) {
}
