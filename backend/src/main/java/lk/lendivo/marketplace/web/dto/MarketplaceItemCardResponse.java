package lk.lendivo.marketplace.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;

public record MarketplaceItemCardResponse(
        UUID id,
        String name,
        String shortDescription,
        Long categoryId,
        String categoryName,
        BigDecimal rentalRate,
        RentalRateUnit rentalRateUnit,
        BigDecimal refundableDeposit,
        int listedQuantity,
        String itemLocation,
        String primaryImageUrl,
        int imageCount,
        MarketplaceProviderSummary provider,
        MarketplaceConditionSummary conditionSummary,
        Instant createdAt
) {
}
