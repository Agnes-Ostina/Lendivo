package lk.lendivo.admin.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;

public record AdminProviderSummaryResponse(
        UUID id,
        UUID userId,
        String ownerFullName,
        String ownerEmail,
        String ownerAccountStatus,
        ProviderType providerType,
        String displayName,
        String city,
        String district,
        VerificationStatus verificationStatus,
        boolean reviewable,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminProviderSummaryResponse from(ProviderProfile profile) {
        return new AdminProviderSummaryResponse(
                profile.getId(),
                profile.getUser().getId(),
                profile.getUser().getFullName(),
                profile.getUser().getEmail(),
                profile.getUser().getAccountStatus(),
                profile.getProviderType(),
                profile.getDisplayName(),
                profile.getCity(),
                profile.getDistrict(),
                profile.getVerificationStatus(),
                profile.getProviderType().requiresAdminReview()
                        && profile.getVerificationStatus() == VerificationStatus.PENDING,
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }
}
