package lk.lendivo.admin.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.catalogue.domain.ListingStatus;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemCondition;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.catalogue.web.dto.ItemConditionResponse;
import lk.lendivo.catalogue.web.dto.RentalItemImageResponse;

public record AdminListingDetailResponse(
        UUID id,
        String name,
        String description,
        Long categoryId,
        String categoryName,
        RentalItemOwnerType ownerType,
        UUID shopId,
        String shopName,
        UUID providerProfileId,
        String providerDisplayName,
        String ownerEmail,
        BigDecimal rentalRate,
        RentalRateUnit rentalRateUnit,
        BigDecimal refundableDeposit,
        int totalQuantity,
        ListingStatus listingStatus,
        String moderationReason,
        UUID moderatedByUserId,
        String moderatedByName,
        Instant moderatedAt,
        ItemConditionResponse condition,
        List<RentalItemImageResponse> images,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminListingDetailResponse from(
            RentalItem item,
            RentalItemCondition condition,
            List<RentalItemImageResponse> images
    ) {
        var profile = item.getOwnerType() == RentalItemOwnerType.SHOP
                ? item.getShop().getProviderProfile()
                : item.getProviderProfile();
        return new AdminListingDetailResponse(
                item.getId(),
                item.getName(),
                item.getDescription(),
                item.getCategory().getId(),
                item.getCategory().getName(),
                item.getOwnerType(),
                item.getShop() != null ? item.getShop().getId() : null,
                item.getShop() != null ? item.getShop().getName() : null,
                profile.getId(),
                profile.getDisplayName(),
                profile.getUser().getEmail(),
                item.getRentalRate(),
                item.getRentalRateUnit(),
                item.getRefundableDeposit(),
                item.getTotalQuantity(),
                item.getListingStatus(),
                item.getModerationReason(),
                item.getModeratedByUser() != null ? item.getModeratedByUser().getId() : null,
                item.getModeratedByUser() != null ? item.getModeratedByUser().getFullName() : null,
                item.getModeratedAt(),
                condition != null ? ItemConditionResponse.from(condition) : null,
                images,
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }
}
