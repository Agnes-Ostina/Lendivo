package lk.lendivo.provider.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;

public record ProviderProfileResponse(
        UUID id,
        UUID userId,
        ProviderType providerType,
        String displayName,
        String contactPersonName,
        String contactEmail,
        String contactPhone,
        String addressLine,
        String city,
        String district,
        String postalCode,
        String description,
        String nicNumber,
        VerificationStatus verificationStatus,
        boolean requiresVerification,
        boolean eligibleToPublishListings,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProviderProfileResponse from(ProviderProfile profile) {
        return new ProviderProfileResponse(
                profile.getId(),
                profile.getUser().getId(),
                profile.getProviderType(),
                profile.getDisplayName(),
                profile.getContactPersonName(),
                profile.getContactEmail(),
                profile.getContactPhone(),
                profile.getAddressLine(),
                profile.getCity(),
                profile.getDistrict(),
                profile.getPostalCode(),
                profile.getDescription(),
                profile.getNicNumber(),
                profile.getVerificationStatus(),
                profile.getProviderType().requiresAdminReview(),
                profile.isEligibleToPublishListings(),
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }
}
