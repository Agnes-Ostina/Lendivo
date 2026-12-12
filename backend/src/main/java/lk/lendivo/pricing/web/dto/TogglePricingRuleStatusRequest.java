package lk.lendivo.pricing.web.dto;

import jakarta.validation.constraints.NotNull;

public record TogglePricingRuleStatusRequest(
        @NotNull(message = "Active flag is required.")
        Boolean active
) {
}
