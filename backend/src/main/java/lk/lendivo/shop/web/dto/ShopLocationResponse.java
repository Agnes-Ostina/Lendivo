package lk.lendivo.shop.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.shop.domain.ShopLocation;
import lk.lendivo.shop.domain.ShopStatus;

public record ShopLocationResponse(
        UUID id,
        UUID shopId,
        String locationName,
        String addressLine,
        String city,
        String district,
        BigDecimal latitude,
        BigDecimal longitude,
        String contactPhone,
        String operatingHours,
        boolean primaryLocation,
        ShopStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static ShopLocationResponse from(ShopLocation location) {
        return new ShopLocationResponse(
                location.getId(),
                location.getShop().getId(),
                location.getLocationName(),
                location.getAddressLine(),
                location.getCity(),
                location.getDistrict(),
                location.getLatitude(),
                location.getLongitude(),
                location.getContactPhone(),
                location.getOperatingHours(),
                location.isPrimaryLocation(),
                location.getStatus(),
                location.getCreatedAt(),
                location.getUpdatedAt()
        );
    }
}
