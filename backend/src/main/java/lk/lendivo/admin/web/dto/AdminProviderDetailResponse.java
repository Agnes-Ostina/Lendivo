package lk.lendivo.admin.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;

public record AdminProviderDetailResponse(
        UUID id,
        UUID userId,
        String ownerFullName,
        String ownerEmail,
        String ownerAccountStatus,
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
        boolean requiresAdminReview,
        boolean reviewable,
        String verificationNote,
        UUID verifiedByUserId,
        String verifiedByName,
        Instant verifiedAt,
        int shopCount,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminProviderDetailResponse from(ProviderProfile profile, int shopCount) {
        return new AdminProviderDetailResponse(
                profile.getId(),
                profile.getUser().getId(),
                profile.getUser().getFullName(),
                profile.getUser().getEmail(),
                profile.getUser().getAccountStatus(),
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
                profile.getProviderType().requiresAdminReview()
                        && profile.getVerificationStatus() == VerificationStatus.PENDING,
                profile.getVerificationNote(),
                profile.getVerifiedByUser() != null ? profile.getVerifiedByUser().getId() : null,
                profile.getVerifiedByUser() != null ? profile.getVerifiedByUser().getFullName() : null,
                profile.getVerifiedAt(),
                shopCount,
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }
}
