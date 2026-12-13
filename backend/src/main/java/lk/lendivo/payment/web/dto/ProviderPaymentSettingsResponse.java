package lk.lendivo.payment.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.payment.domain.ProviderPaymentSettings;
import lk.lendivo.provider.domain.ProviderProfile;

public record ProviderPaymentSettingsResponse(
        UUID providerProfileId,
        String providerDisplayName,
        boolean onlinePaymentEnabled,
        boolean payAtShopEnabled,
        Instant updatedAt
) {
    public static ProviderPaymentSettingsResponse from(ProviderPaymentSettings settings) {
        return new ProviderPaymentSettingsResponse(
                settings.getProviderProfile().getId(),
                settings.getProviderProfile().getDisplayName(),
                settings.isOnlinePaymentEnabled(),
                settings.isPayAtShopEnabled(),
                settings.getUpdatedAt()
        );
    }

    public static ProviderPaymentSettingsResponse defaultFor(ProviderProfile profile) {
        return new ProviderPaymentSettingsResponse(
                profile.getId(),
                profile.getDisplayName(),
                true,
                false,
                profile.getUpdatedAt()
        );
    }
}
