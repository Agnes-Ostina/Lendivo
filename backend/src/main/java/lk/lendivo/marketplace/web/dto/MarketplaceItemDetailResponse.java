package lk.lendivo.marketplace.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;

public record MarketplaceItemDetailResponse(
        UUID id,
        String name,
        String description,
        Long categoryId,
        String categoryName,
        BigDecimal rentalRate,
        RentalRateUnit rentalRateUnit,
        BigDecimal refundableDeposit,
        int listedQuantity,
        String availabilityNote,
        String itemLocation,
        List<MarketplaceItemImageResponse> images,
        MarketplaceConditionSummary condition,
        MarketplaceProviderDetail provider,
        Instant createdAt,
        Instant updatedAt
) {
}
