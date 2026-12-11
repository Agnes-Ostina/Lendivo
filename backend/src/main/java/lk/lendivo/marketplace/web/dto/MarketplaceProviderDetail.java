package lk.lendivo.marketplace.web.dto;

import lk.lendivo.catalogue.domain.RentalItemOwnerType;

public record MarketplaceProviderDetail(
        RentalItemOwnerType providerType,
        String displayName,
        String description,
        String city,
        String district,
        String locationLabel,
        String branchName,
        String operatingHours,
        String rentalTerms,
        boolean verified
) {
}
