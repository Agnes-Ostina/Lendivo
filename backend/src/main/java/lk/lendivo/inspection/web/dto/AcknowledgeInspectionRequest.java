package lk.lendivo.inspection.web.dto;

import jakarta.validation.constraints.Size;

public record AcknowledgeInspectionRequest(
        @Size(max = 500, message = "Acknowledgement note must not exceed 500 characters.")
        String note
) {
}
