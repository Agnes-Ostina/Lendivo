package lk.lendivo.provider.web.dto;

import java.util.UUID;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;

public record ProviderOnboardingStatusResponse(
        boolean hasProfile,
        UUID profileId,
        ProviderType providerType,
        VerificationStatus verificationStatus,
        boolean requiresVerification,
        boolean eligibleToPublishListings
) {
    public static ProviderOnboardingStatusResponse notOnboarded(ProviderType providerType) {
        return new ProviderOnboardingStatusResponse(
                false,
                null,
                providerType,
                null,
                providerType.requiresAdminReview(),
                false
        );
    }

    public static ProviderOnboardingStatusResponse from(ProviderProfile profile) {
        return new ProviderOnboardingStatusResponse(
                true,
                profile.getId(),
                profile.getProviderType(),
                profile.getVerificationStatus(),
                profile.getProviderType().requiresAdminReview(),
                profile.isEligibleToPublishListings()
        );
    }
}
