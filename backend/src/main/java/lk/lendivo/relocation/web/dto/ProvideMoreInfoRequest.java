package lk.lendivo.relocation.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProvideMoreInfoRequest(
        @NotBlank(message = "A response message is required.")
        @Size(max = 1500, message = "Response must not exceed 1500 characters.")
        String responseMessage
) {
}
