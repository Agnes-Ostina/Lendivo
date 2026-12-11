package lk.lendivo.marketplace.web.dto;

import lk.lendivo.catalogue.domain.RentalItemOwnerType;

public record MarketplaceProviderSummary(
        RentalItemOwnerType providerType,
        String displayName,
        String city,
        String district,
        String locationLabel,
        boolean verified
) {
}
