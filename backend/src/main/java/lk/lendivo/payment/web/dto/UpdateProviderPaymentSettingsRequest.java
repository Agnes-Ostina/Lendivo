package lk.lendivo.payment.web.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record UpdateProviderPaymentSettingsRequest(
        UUID providerProfileId,
        @NotNull(message = "Online payment flag is required.")
        Boolean onlinePaymentEnabled,
        @NotNull(message = "Pay-at-shop flag is required.")
        Boolean payAtShopEnabled
) {
}
