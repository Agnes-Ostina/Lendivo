package lk.lendivo.admin.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.ListingStatus;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.domain.RentalRateUnit;

public record AdminListingSummaryResponse(
        UUID id,
        String name,
        Long categoryId,
        String categoryName,
        RentalItemOwnerType ownerType,
        UUID shopId,
        String shopName,
        UUID providerProfileId,
        String providerDisplayName,
        BigDecimal rentalRate,
        RentalRateUnit rentalRateUnit,
        BigDecimal refundableDeposit,
        int totalQuantity,
        ListingStatus listingStatus,
        String moderationReason,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminListingSummaryResponse from(RentalItem item) {
        var profile = item.getOwnerType() == RentalItemOwnerType.SHOP
                ? item.getShop().getProviderProfile()
                : item.getProviderProfile();
        return new AdminListingSummaryResponse(
                item.getId(),
                item.getName(),
                item.getCategory().getId(),
                item.getCategory().getName(),
                item.getOwnerType(),
                item.getShop() != null ? item.getShop().getId() : null,
                item.getShop() != null ? item.getShop().getName() : null,
                profile.getId(),
                profile.getDisplayName(),
                item.getRentalRate(),
                item.getRentalRateUnit(),
                item.getRefundableDeposit(),
                item.getTotalQuantity(),
                item.getListingStatus(),
                item.getModerationReason(),
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }
}
