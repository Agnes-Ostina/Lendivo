package lk.lendivo.shop.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.shop.domain.Shop;
import lk.lendivo.shop.domain.ShopStatus;

public record ShopResponse(
        UUID id,
        UUID providerProfileId,
        UUID ownerUserId,
        String name,
        String description,
        String contactPhone,
        String contactEmail,
        String rentalTerms,
        ShopStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static ShopResponse from(Shop shop) {
        return new ShopResponse(
                shop.getId(),
                shop.getProviderProfile().getId(),
                shop.getProviderProfile().getUser().getId(),
                shop.getName(),
                shop.getDescription(),
                shop.getContactPhone(),
                shop.getContactEmail(),
                shop.getRentalTerms(),
                shop.getStatus(),
                shop.getCreatedAt(),
                shop.getUpdatedAt()
        );
    }
}
