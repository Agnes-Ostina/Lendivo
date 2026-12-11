package lk.lendivo.catalogue.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.catalogue.domain.ListingStatus;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemCondition;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.domain.RentalRateUnit;

public record RentalItemResponse(
        UUID id,
        RentalItemOwnerType ownerType,
        UUID shopId,
        String shopName,
        UUID shopLocationId,
        String shopLocationName,
        UUID providerProfileId,
        String locationSummary,
        Long categoryId,
        String categoryName,
        String name,
        String description,
        BigDecimal rentalRate,
        RentalRateUnit rentalRateUnit,
        BigDecimal refundableDeposit,
        int totalQuantity,
        ListingStatus listingStatus,
        ItemConditionResponse condition,
        List<RentalItemImageResponse> images,
        Instant createdAt,
        Instant updatedAt
) {
    public static RentalItemResponse from(
            RentalItem item,
            RentalItemCondition condition,
            List<RentalItemImageResponse> images
    ) {
        UUID shopId = item.getShop() != null ? item.getShop().getId() : null;
        String shopName = item.getShop() != null ? item.getShop().getName() : null;
        UUID shopLocationId = item.getShopLocation() != null ? item.getShopLocation().getId() : null;
        String shopLocationName = item.getShopLocation() != null ? item.getShopLocation().getLocationName() : null;
        UUID providerProfileId = item.getProviderProfile() != null ? item.getProviderProfile().getId() : null;

        String locationSummary;
        if (item.getShopLocation() != null) {
            locationSummary = item.getShopLocation().getLocationName()
                    + " (" + item.getShopLocation().getCity() + ", " + item.getShopLocation().getDistrict() + ")";
        } else if (item.getShop() != null) {
            locationSummary = item.getShop().getName();
        } else if (item.getProviderProfile() != null) {
            locationSummary = item.getProviderProfile().getCity() + ", " + item.getProviderProfile().getDistrict();
        } else {
            locationSummary = null;
        }

        return new RentalItemResponse(
                item.getId(),
                item.getOwnerType(),
                shopId,
                shopName,
                shopLocationId,
                shopLocationName,
                providerProfileId,
                locationSummary,
                item.getCategory().getId(),
                item.getCategory().getName(),
                item.getName(),
                item.getDescription(),
                item.getRentalRate(),
                item.getRentalRateUnit(),
                item.getRefundableDeposit(),
                item.getTotalQuantity(),
                item.getListingStatus(),
                condition != null ? ItemConditionResponse.from(condition) : null,
                images,
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }
}
