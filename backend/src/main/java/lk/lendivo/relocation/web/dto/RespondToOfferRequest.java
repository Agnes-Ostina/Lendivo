package lk.lendivo.relocation.web.dto;

import jakarta.validation.constraints.Size;

public record RespondToOfferRequest(
        @Size(max = 1000, message = "Response note must not exceed 1000 characters.")
        String responseNote
) {
}
