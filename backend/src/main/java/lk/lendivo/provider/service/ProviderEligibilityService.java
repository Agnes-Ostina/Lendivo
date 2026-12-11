package lk.lendivo.provider.service;

import java.util.UUID;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;
import lk.lendivo.provider.exception.ProviderNotApprovedException;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reusable provider eligibility guard for future listing and inventory workflows.
 *
 * Approval rules:
 * - SHOP_OWNER and INDIVIDUAL_LENDER must have an existing provider profile with
 *   VerificationStatus.APPROVED before publishing rental listings.
 * - RELOCATION_SELLER does not publish rental listings directly (relocation belongings
 *   are submitted to shops in a later issue).
 */
@Service
public class ProviderEligibilityService {

    private final ProviderProfileRepository providerProfileRepository;

    public ProviderEligibilityService(ProviderProfileRepository providerProfileRepository) {
        this.providerProfileRepository = providerProfileRepository;
    }

    @Transactional(readOnly = true)
    public boolean canPublishListings(UUID userId, ProviderType providerType) {
        if (userId == null || providerType == null || !providerType.isRentalListingCapable()) {
            return false;
        }
        return providerProfileRepository.findByUserIdAndProviderType(userId, providerType)
                .map(ProviderProfile::isEligibleToPublishListings)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public void assertCanPublishListings(UUID userId, ProviderType providerType) {
        if (providerType == null || !providerType.isRentalListingCapable()) {
            throw new ProviderNotApprovedException(
                    "This provider type is not eligible to publish rental listings.");
        }

        ProviderProfile profile = providerProfileRepository.findByUserIdAndProviderType(userId, providerType)
                .orElseThrow(() -> new ProviderNotApprovedException(
                        "Complete your provider profile before publishing listings."));

        if (providerType.requiresAdminReview() && profile.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ProviderNotApprovedException(
                    "Your provider profile must be approved by an administrator before publishing listings.");
        }
    }
}
