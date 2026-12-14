package lk.lendivo.admin.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateUserAccountStatusRequest(
        @NotBlank(message = "Target account status is required.")
        String targetStatus,

        @Size(max = 1000, message = "Reason must not exceed 1000 characters.")
        String reason
) {
}
