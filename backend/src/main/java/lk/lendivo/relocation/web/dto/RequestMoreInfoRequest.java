package lk.lendivo.relocation.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RequestMoreInfoRequest(
        @NotBlank(message = "A clear description of the required information is mandatory.")
        @Size(max = 1500, message = "Message must not exceed 1500 characters.")
        String message
) {
}
